package com.reels.module.team.controller;

import com.reels.common.PageResult;
import com.reels.common.Result;
import com.reels.common.tenant.RequirePermission;
import com.reels.module.team.dto.AddTeamMemberRequest;
import com.reels.module.team.dto.CreateTeamMemberRequest;
import com.reels.module.team.dto.FeishuSyncRequest;
import com.reels.module.team.dto.FeishuSyncResult;
import com.reels.module.team.dto.TeamMemberDTO;
import com.reels.module.team.dto.TeamMemberQuery;
import com.reels.module.team.dto.UpdateMemberEmailRequest;
import com.reels.module.team.dto.UpdateMemberNotesRequest;
import com.reels.module.team.dto.UpdateMemberPasswordRequest;
import com.reels.module.team.dto.UpdateTeamMemberRoleRequest;
import com.reels.module.team.service.TeamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M1-015 团队管理 controller · 5 端点。
 *
 * 权限(brainstorming Q3 a):
 *   - GET /members                · 无(logged-in + switch-ws)
 *   - POST /members               · member:manage
 *   - PUT /members/{id}/role      · role:assign
 *   - DELETE /members/{id}        · member:manage
 *   - POST /sync-feishu           · member:manage(M1 noop 但仍鉴权)
 */
@RestController
@RequestMapping("/api/v1/team")
@RequiredArgsConstructor
public class TeamController {

    private final TeamService teamService;

    @GetMapping("/members")
    public Result<PageResult<TeamMemberDTO>> list(@Valid @ModelAttribute TeamMemberQuery query) {
        return Result.ok(teamService.list(query));
    }

    @PostMapping("/members")
    @RequirePermission("member:manage")
    public Result<TeamMemberDTO> add(@Valid @RequestBody AddTeamMemberRequest req) {
        return Result.ok(teamService.add(req));
    }

    /** V27 · 管理员直接新建账号并加入当前工作区 */
    @PostMapping("/members/create")
    @RequirePermission("member:manage")
    public Result<TeamMemberDTO> create(@Valid @RequestBody CreateTeamMemberRequest req) {
        return Result.ok(teamService.create(req));
    }

    /** V27 · 管理员重置成员密码 */
    @PutMapping("/members/{userId}/password")
    @RequirePermission("member:manage")
    public Result<Void> updatePassword(@PathVariable Long userId,
                                       @Valid @RequestBody UpdateMemberPasswordRequest req) {
        teamService.updatePassword(userId, req);
        return Result.ok();
    }

    /** 管理员修改成员邮箱 */
    @PutMapping("/members/{userId}/email")
    @RequirePermission("member:manage")
    public Result<Void> updateEmail(@PathVariable Long userId,
                                    @Valid @RequestBody UpdateMemberEmailRequest req) {
        teamService.updateEmail(userId, req);
        return Result.ok();
    }

    /** V27 · 更新成员工作区级备注 */
    @PutMapping("/members/{userId}/notes")
    @RequirePermission("member:manage")
    public Result<TeamMemberDTO> updateNotes(@PathVariable Long userId,
                                             @Valid @RequestBody UpdateMemberNotesRequest req) {
        return Result.ok(teamService.updateNotes(userId, req));
    }

    @PutMapping("/members/{userId}/role")
    @RequirePermission("role:assign")
    public Result<TeamMemberDTO> updateRole(@PathVariable Long userId,
                                            @Valid @RequestBody UpdateTeamMemberRoleRequest req) {
        return Result.ok(teamService.updateRole(userId, req));
    }

    @DeleteMapping("/members/{userId}")
    @RequirePermission("member:manage")
    public Result<Void> remove(@PathVariable Long userId) {
        teamService.remove(userId);
        return Result.ok();
    }

    @PostMapping("/sync-feishu")
    @RequirePermission("member:manage")
    public Result<FeishuSyncResult> syncFeishu(@RequestBody(required = false) FeishuSyncRequest req) {
        FeishuSyncResult r = new FeishuSyncResult();
        r.setSuccess(false);
        r.setReason("M1 未接真飞书,请在 M2 启用");
        r.setAdded(0);
        r.setUpdated(0);
        r.setRemoved(0);
        return Result.ok(r);
    }
}
