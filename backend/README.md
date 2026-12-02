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

## ECS 运行配置

用 [`deploy/face-checkin.env.example`](../deploy/face-checkin.env.example) 配置后端监听地址、标准照目录、MySQL 和 FRS。部署时将实际值写入 ECS 的 `/etc/face-checkin/face-checkin.env`，由 root 持有，权限设为 `0600`。安装 [`deploy/face-checkin.service`](../deploy/face-checkin.service) 后，修改配置需执行 `sudo systemctl restart face-checkin`。该服务使用 `face-checkin` 系统账号运行，JAR 位于 `/opt/face-checkin/backend.jar`。

公网地址和证书由 Nginx 站点配置指定。SSH 登录凭据在登录服务器时单独使用。MySQL 和 Spring Boot 保持监听 `127.0.0.1`。

## 启用 FRS

设置 `FACE_CHECKIN_FRS_ENABLED=true`，并为后端进程提供 `FRS_REGION`、`FRS_PROJECT_ID`、`FRS_FACE_SET_NAME`、`HUAWEICLOUD_SDK_AK` 和 `HUAWEICLOUD_SDK_SK`。使用已经创建且与项目 ID 同区域的人脸库，IAM 凭据需要人脸检测、搜索、添加和删除权限。升级已有部署时沿用原人脸库和标准照目录。

FRS 关闭时，读取历史记录、登录和健康检查仍可用，注册、补录和新的打卡返回 `503 FACE_SERVICE_UNAVAILABLE`。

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

换照先录入新照，再更新有效映射。删除标准照后立即停用映射，保留历史考勤。后台会清理旧文件和云端记录，并对失败任务自动重试。照片录入或数据库写入失败时，后台也会回收本次新增的资源。

## 签到与考勤

签到先调用 [人脸检测](https://support.huaweicloud.com/api-face/face_02_0084.html)，再调用 [人脸搜索](https://support.huaweicloud.com/api-face/face_02_0086.html) 查询候选人。只接受数据库中仍有效的标准照映射，并比较达标候选人的分差。现场照随请求清理，数据库保存请求编号、照片摘要、打卡时间和首次响应快照。考勤按北京时间取当天最早和最晚的有效打卡。

| 环境变量 | 默认值 | 用途 |
| --- | ---: | --- |
| `FRS_SEARCH_THRESHOLD` | 0.93 | 识别阈值 |
| `FRS_AMBIGUITY_GAP` | 0.03 | 两个达标候选人的最小相似度分差 |
| `FRS_SEARCH_LIMIT` | 50 | 单次搜索返回的最大候选数 |
| `FRS_DETECT_QPS`、`FRS_SEARCH_QPS` | 各 2 | 本进程每秒允许发起的检测与搜索调用数 |
| `FACE_CHECKIN_WORKERS` | 4 | 同时进行检测和搜索的打卡请求数上限 |
| `FACE_CHECKIN_QUEUE`、`FACE_CHECKIN_QUEUE_WAIT_MS` | 8、1500 | 打卡等待队列长度和最长等待毫秒数 |

阈值是联调初始值，需用已录入、未录入和相似样本校准。检测和搜索的限速按部署账号的实际配额调整。

更换 JAR 后启动服务会自动运行 Flyway V2，新增打卡、重试和照片清理所用的表。

## 登录联调

用已注册的测试账号在 Vue 登录，刷新页面后应能恢复会话。在标准照页确认显示本人照片，再退出登录。退出后用原会话请求标准照或当前会话均返回 `401`。学生访问他人的照片返回 `403`，管理员可以查看他人的标准照。

会话保存在当前 Spring Boot 进程中，闲置 30 分钟或服务重启后需要重新登录。会话 Cookie 设置了 `Secure`、`HttpOnly` 和 `SameSite=Lax`。本机浏览器联调请通过 Vite 的 `localhost` 地址操作，公网和手机联调使用配置好证书的 HTTPS 站点。

管理员账号由部署人员授权。让指定成员先注册，然后在 ECS 本机执行以下命令，将示例学号替换成该成员的真实学号。

```bash
sudo mysql face_checkin -e "UPDATE users SET role='ADMIN' WHERE student_no='000000001'"
```
