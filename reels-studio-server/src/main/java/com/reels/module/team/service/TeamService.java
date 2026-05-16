package com.reels.module.team.service;

import com.reels.common.ErrorCode;
import com.reels.common.PageResult;
import com.reels.common.tenant.TenantContext;
import com.reels.module.auth.entity.UserAccount;
import com.reels.module.auth.mapper.UserAccountMapper;
import com.reels.module.team.dto.AddTeamMemberRequest;
import com.reels.module.team.dto.CreateTeamMemberRequest;
import com.reels.module.team.dto.TeamMemberDTO;
import com.reels.module.team.dto.TeamMemberQuery;
import com.reels.module.team.dto.UpdateMemberNotesRequest;
import com.reels.module.team.dto.UpdateMemberEmailRequest;
import com.reels.module.team.dto.UpdateMemberPasswordRequest;
import com.reels.module.team.dto.UpdateTeamMemberRoleRequest;
import com.reels.module.team.entity.TeamMemberRow;
import com.reels.module.team.mapper.TeamMemberMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class TeamService {

    private static final Map<String, String> ROLE_LABELS = Map.of(
        "org_admin", "组织管理员",
        "creator",   "创作者",
        "reviewer",  "审核员"
    );

    private final TeamMemberMapper mapper;
    private final UserAccountMapper userAccountMapper;

    public PageResult<TeamMemberDTO> list(TeamMemberQuery q) {
        requireOrg();
        requireWorkspace();

        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 20 : Math.min(q.getSize(), 100);
        int offset = (page - 1) * size;

        String keyword = (q.getKeyword() == null) ? null : q.getKeyword().trim();
        if (keyword != null && keyword.isEmpty()) keyword = null;

        List<TeamMemberRow> rows = mapper.listByQuery(keyword, q.getRole(), offset, size);
        long total = mapper.countByQuery(keyword, q.getRole());

        List<TeamMemberDTO> items = rows.stream().map(this::toDTO).toList();
        return PageResult.of(items, total, page, size);
    }

    @Transactional
    public TeamMemberDTO add(AddTeamMemberRequest req) {
        Long orgId = requireOrg();
        Long wsId = requireWorkspace();
        Long currentUserId = TenantContext.userId();

        // 守护 1:400010 CANNOT_AFFECT_SELF
        if (req.getUserId().equals(currentUserId)) {
            throw ErrorCode.CANNOT_AFFECT_SELF.toException();
        }

        // 守护 2:404001 USER_NOT_FOUND · target 必须是当前 org 成员
        if (mapper.existsInOrg(req.getUserId(), orgId) == null) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }

        // 守护 3:400009 MEMBER_ALREADY_EXISTS
        if (mapper.findByUserAndWorkspace(req.getUserId()) != null) {
            throw ErrorCode.MEMBER_ALREADY_EXISTS.toException();
        }

        // 守护 4:org_admin 直接添加禁止 · Bean Validation @Pattern 已兜底,此处无需重查

        TeamMemberRow row = new TeamMemberRow();
        row.setUserId(req.getUserId());
        row.setWorkspaceId(wsId);
        row.setOrgId(orgId);
        row.setRole(req.getRole());
        row.setInvitedBy(currentUserId);
        mapper.insert(row);

        TeamMemberRow fresh = mapper.findByUserAndWorkspace(req.getUserId());
        if (fresh == null) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
        return toDTO(fresh);
    }

    @Transactional
    public TeamMemberDTO updateRole(Long targetUserId, UpdateTeamMemberRoleRequest req) {
        Long orgId = requireOrg();
        Long wsId = requireWorkspace();
        Long currentUserId = TenantContext.userId();
        String currentRole = TenantContext.role();

        // 守护 1:400011 CANNOT_CHANGE_SELF_ROLE
        if (targetUserId.equals(currentUserId)) {
            throw ErrorCode.CANNOT_CHANGE_SELF_ROLE.toException();
        }

        // 守护 2:404007 MEMBER_NOT_FOUND
        TeamMemberRow existing = mapper.findByUserAndWorkspace(targetUserId);
        if (existing == null) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        // super admin 快速路:绕过 400012/400013,保留 400011 自守
        if (!TenantContext.isSuperAdmin()) {
            // 守护 3:400012 CANNOT_ASSIGN_ORG_ADMIN
            if ("org_admin".equals(req.getRole()) && !"org_admin".equals(currentRole)) {
                throw ErrorCode.CANNOT_ASSIGN_ORG_ADMIN.toException();
            }
            // 守护 4:400013 CANNOT_AFFECT_LAST_ORG_ADMIN(降级分支)
            if ("org_admin".equals(existing.getRole()) && !"org_admin".equals(req.getRole())) {
                if (mapper.countOrgAdmins() <= 1) {
                    throw ErrorCode.CANNOT_AFFECT_LAST_ORG_ADMIN.toException();
                }
            }
        }

        int rows = mapper.updateRole(targetUserId, wsId, orgId, req.getRole());
        if (rows == 0) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        TeamMemberRow fresh = mapper.findByUserAndWorkspace(targetUserId);
        return toDTO(fresh);
    }

    /**
     * V27 · 管理员直接新建账号并加入当前工作区。
     * 邮箱已注册 → 400027 EMAIL_ALREADY_REGISTERED（不降级到"加入已有用户"以保证流程单一）。
     */
    @Transactional
    public TeamMemberDTO create(CreateTeamMemberRequest req) {
        Long orgId = requireOrg();
        Long wsId = requireWorkspace();
        Long currentUserId = TenantContext.userId();

        String email = req.getEmail().trim().toLowerCase();

        if (userAccountMapper.findByEmail(email) != null) {
            throw ErrorCode.EMAIL_ALREADY_REGISTERED.toException();
        }

        UserAccount ua = new UserAccount();
        ua.setUserId(generateUserCode());
        ua.setEmail(email);
        ua.setDisplayName(req.getDisplayName().trim());
        ua.setPasswordHash(BCrypt.hashpw(req.getPassword(), BCrypt.gensalt(12)));
        ua.setStatus("active");
        ua.setIsSuperAdmin(false);
        userAccountMapper.insert(ua);

        TeamMemberRow row = new TeamMemberRow();
        row.setUserId(ua.getId());
        row.setWorkspaceId(wsId);
        row.setOrgId(orgId);
        row.setRole(req.getRole());
        row.setInvitedBy(currentUserId);
        row.setNotes(req.getNotes());
        mapper.insert(row);

        TeamMemberRow fresh = mapper.findByUserAndWorkspace(ua.getId());
        if (fresh == null) {
            throw ErrorCode.INTERNAL_ERROR.toException();
        }
        return toDTO(fresh);
    }

    /**
     * V27 · 管理员一键重置成员密码（不需管理员二次确认）。
     */
    @Transactional
    public void updatePassword(Long targetUserId, UpdateMemberPasswordRequest req) {
        requireOrg();
        requireWorkspace();
        Long currentUserId = TenantContext.userId();

        if (targetUserId.equals(currentUserId)) {
            throw ErrorCode.CANNOT_AFFECT_SELF.toException();
        }

        TeamMemberRow existing = mapper.findByUserAndWorkspace(targetUserId);
        if (existing == null) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        String hash = BCrypt.hashpw(req.getNewPassword(), BCrypt.gensalt(12));
        int rows = userAccountMapper.updatePasswordHash(targetUserId, hash);
        if (rows == 0) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }
    }

    /**
     * 管理员修改成员邮箱。不允许修改自己,不允许与其他账号冲突。
     */
    @Transactional
    public void updateEmail(Long targetUserId, UpdateMemberEmailRequest req) {
        requireOrg();
        requireWorkspace();
        Long currentUserId = TenantContext.userId();

        if (targetUserId.equals(currentUserId)) {
            throw ErrorCode.CANNOT_AFFECT_SELF.toException();
        }

        TeamMemberRow existing = mapper.findByUserAndWorkspace(targetUserId);
        if (existing == null) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        String newEmail = req.getEmail().trim().toLowerCase();
        UserAccount target = userAccountMapper.findById(targetUserId);
        if (target == null) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }
        if (newEmail.equalsIgnoreCase(target.getEmail())) {
            throw ErrorCode.EMAIL_SAME_AS_CURRENT.toException();
        }

        UserAccount occupied = userAccountMapper.findByEmail(newEmail);
        if (occupied != null && !occupied.getId().equals(targetUserId)) {
            throw ErrorCode.EMAIL_ALREADY_REGISTERED.toException();
        }

        int rows = userAccountMapper.updateEmail(targetUserId, newEmail);
        if (rows == 0) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }
        log.info("[team] admin updated email userId={} newEmail={}", targetUserId, newEmail);
    }

    /**
     * V27 · 更新成员备注（工作区级）。允许空字符串或 null 清空。
     */
    @Transactional
    public TeamMemberDTO updateNotes(Long targetUserId, UpdateMemberNotesRequest req) {
        Long orgId = requireOrg();
        Long wsId = requireWorkspace();

        TeamMemberRow existing = mapper.findByUserAndWorkspace(targetUserId);
        if (existing == null) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        String notes = req.getNotes();
        if (notes != null && notes.isEmpty()) notes = null;

        int rows = mapper.updateNotes(targetUserId, wsId, orgId, notes);
        if (rows == 0) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        TeamMemberRow fresh = mapper.findByUserAndWorkspace(targetUserId);
        return toDTO(fresh);
    }

    @Transactional
    public void remove(Long targetUserId) {
        Long orgId = requireOrg();
        Long wsId = requireWorkspace();
        Long currentUserId = TenantContext.userId();
        String currentRole = TenantContext.role();

        // 守护 1:400010 CANNOT_AFFECT_SELF
        if (targetUserId.equals(currentUserId)) {
            throw ErrorCode.CANNOT_AFFECT_SELF.toException();
        }

        // 守护 2:404007 MEMBER_NOT_FOUND
        TeamMemberRow existing = mapper.findByUserAndWorkspace(targetUserId);
        if (existing == null) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }

        // super admin 快速路:绕过 400014/400013
        if (!TenantContext.isSuperAdmin()) {
            // 守护 3:400014 CANNOT_REMOVE_ORG_ADMIN_AS_WS_ADMIN
            if ("org_admin".equals(existing.getRole()) && !"org_admin".equals(currentRole)) {
                throw ErrorCode.CANNOT_REMOVE_ORG_ADMIN_AS_WS_ADMIN.toException();
            }
            // 守护 4:400013 CANNOT_AFFECT_LAST_ORG_ADMIN(移除分支)
            if ("org_admin".equals(existing.getRole())) {
                if (mapper.countOrgAdmins() <= 1) {
                    throw ErrorCode.CANNOT_AFFECT_LAST_ORG_ADMIN.toException();
                }
            }
        }

        int rows = mapper.delete(targetUserId, wsId, orgId);
        if (rows == 0) {
            throw ErrorCode.MEMBER_NOT_FOUND.toException();
        }
    }

    // ---------- helpers ----------

    private String generateUserCode() {
        // USR + 9 位随机数字，冲突概率极低；唯一约束兜底
        int n = ThreadLocalRandom.current().nextInt(0, 1_000_000_000);
        return String.format("USR-%09d", n);
    }

    private Long requireOrg() {
        Long orgId = TenantContext.orgId();
        if (orgId == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        return orgId;
    }

    private Long requireWorkspace() {
        Long wsId = TenantContext.workspaceId();
        if (wsId == null) {
            throw ErrorCode.WORKSPACE_NOT_INITIALIZED.toException();
        }
        return wsId;
    }

    private TeamMemberDTO toDTO(TeamMemberRow row) {
        TeamMemberDTO dto = new TeamMemberDTO();
        dto.setId(row.getId());
        dto.setUserId(row.getUserId());
        dto.setUserCode(row.getUserCode());
        dto.setDisplayName(row.getDisplayName());
        dto.setEmail(row.getEmail());
        dto.setAvatarUrl(row.getAvatarUrl());
        dto.setRole(row.getRole());
        dto.setRoleLabel(ROLE_LABELS.getOrDefault(row.getRole(), row.getRole()));
        dto.setJoinedAt(row.getJoinedAt());
        dto.setLastAccessedAt(row.getLastAccessedAt());
        dto.setIsSelf(row.getUserId().equals(TenantContext.userId()));
        dto.setNotes(row.getNotes());
        return dto;
    }
}
