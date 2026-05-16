-- V38__folder_manage_permission.sql
-- 新增 folder:manage 权限，允许所有角色创建和删除文件夹（非空时后端拒绝删除）

INSERT INTO role_permission (role, permission) VALUES
    ('org_admin', 'folder:manage'),
    ('creator',   'folder:manage'),
    ('reviewer',  'folder:manage');
