# 人脸签到后端

Week 2 第一阶段使用 Java 17、Maven、Spring Boot、MyBatis 和 MySQL。后端默认监听 `127.0.0.1:8080`。

## 本地启动

1. 在 MySQL 中创建空数据库 `face_checkin`，并为应用准备账号 `face_checkin`。账号需要在该库内执行迁移和业务读写的权限。
2. 在 PowerShell 设置 `FACE_CHECKIN_DB_PASSWORD` 为数据库账号的实际密码。数据库地址或账号不同时，设置 `FACE_CHECKIN_DB_URL`（JDBC URL）或 `FACE_CHECKIN_DB_USER`。
3. 在 `backend` 目录执行 `mvn spring-boot:run`。Flyway 会按版本执行 `src/main/resources/db/migration` 下的迁移，并记录到 `flyway_schema_history`。再次启动会检查已执行的版本并跳过它们。

```powershell
curl.exe --fail http://127.0.0.1:8080/api/v1/health
```

返回 `{"status":"UP"}` 表示请求已到达 Spring Boot，且 MyBatis 已成功查询 MySQL。启动前端开发服务器后，打开终端显示的 Vite 地址下的 `/api/v1/health`，预期返回相同结果，可验证现有 `/api` 代理。

执行 `mvn package` 生成 `target/face-checkin-backend-0.1.0-SNAPSHOT.jar`。

## 注册阶段与 FRS 的对接项

Week 1 约定的注册顺序是检测照片、写入 FRS 人脸库、保存标准照并提交用户与照片映射。与杨迪涵联调时需要确认 FRS 区域和人脸库配置、检测单人脸的方法、入库返回的 `face_id`、数据库提交失败时删除该人脸的方法，以及服务失败和超时的反馈。`face_photos.face_id` 保存 FRS 返回值，`photo_path` 指向后端私有目录。详见 [Week 1 系统设计](../docs/week1/人脸签到系统简要设计.md)。
