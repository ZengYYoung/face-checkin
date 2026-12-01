# 人脸签到后端

后端使用 Java 17、Maven、Spring Boot、MyBatis 和 MySQL，默认监听 `127.0.0.1:8080`。

## 本地启动

1. 在 MySQL 中创建空数据库 `face_checkin`，并为应用准备账号 `face_checkin`。账号需要在该库内执行迁移和业务读写的权限。
2. 在 PowerShell 设置 `FACE_CHECKIN_DB_PASSWORD` 为数据库账号的实际密码。数据库地址或账号不同时，设置 `FACE_CHECKIN_DB_URL`（JDBC URL）或 `FACE_CHECKIN_DB_USER`。
3. 在 `backend` 目录执行 `mvn spring-boot:run`。Flyway 会按版本执行 `src/main/resources/db/migration` 下的迁移，并记录到 `flyway_schema_history`。再次启动会检查已执行的版本并跳过它们。

```powershell
curl.exe --fail http://127.0.0.1:8080/api/v1/health
```

返回 `{"status":"UP"}` 表示请求已到达 Spring Boot，且 MyBatis 已成功查询 MySQL。启动前端开发服务器后，打开终端显示的 Vite 地址下的 `/api/v1/health`，预期返回相同结果，可验证现有 `/api` 代理。

执行 `mvn package` 生成 `target/face-checkin-backend-0.1.0-SNAPSHOT.jar`。

## 启用注册与 FRS

启用注册时设置 `FACE_CHECKIN_FRS_ENABLED=true`，并为后端进程提供 `FRS_REGION`、`FRS_PROJECT_ID`、`FRS_FACE_SET_NAME`、`HUAWEICLOUD_SDK_AK` 和 `HUAWEICLOUD_SDK_SK`。使用已经创建的人脸库，IAM 凭据应有检测、入库和删除权限。凭据放在运行环境中。默认关闭 FRS 时，健康检查可用，注册返回 `503 FACE_SERVICE_UNAVAILABLE`。

`POST /api/v1/users` 接收 `studentNo`、`name`、`password` 和 `photo` 四个表单字段。后端先检测是否恰好一张脸，再入库并保存标准照，最后在同一个事务写入 `users` 与 `face_photos`。标准照保存在 `FACE_CHECKIN_PHOTO_DIR` 指定的私有目录，默认是工作目录下的 `private/face-photos`，数据库保存相对于该目录的文件名。部署时为此设置一个可持久保存且不在 Nginx 站点目录下的位置。

Spring Boot 默认读取代理转发头并只监听本机。Vite 和 Nginx 需要传递原始站点的主机名、端口和协议，以便后端校验注册请求的来源。以下配置用于现有 HTTPS 站点的 `location /api/`：

```nginx
client_max_body_size 6m;
proxy_set_header Host $http_host;
proxy_set_header Forwarded "";
proxy_set_header X-Forwarded-Host $http_host;
proxy_set_header X-Forwarded-Port $server_port;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header X-Forwarded-Prefix "";
proxy_set_header X-Forwarded-Ssl "";
proxy_pass http://127.0.0.1:8080;
```

后续保存失败时，后端尝试删除本次新增的标准照文件及云端记录。云端清理使用此次注册的 UUID 作为 `external_image_id`，清理失败时服务日志记录该 ID，供联调人员核对并重试。详见 [Week 1 系统设计](../docs/week1/人脸签到系统简要设计.md)。

## 登录联调

用已注册的测试账号在 Vue 登录，刷新页面后应能恢复会话。在标准照页确认显示本人照片，再退出登录。退出后用原会话请求标准照或当前会话均返回 `401`。学生访问他人的照片返回 `403`，管理员可以查看他人的标准照。

会话保存在当前 Spring Boot 进程中，闲置 30 分钟或服务重启后需要重新登录。会话 Cookie 设置了 `Secure`、`HttpOnly` 和 `SameSite=Lax`。本机浏览器联调请通过 Vite 的 `localhost` 地址操作，公网和手机联调使用配置好证书的 HTTPS 站点。
