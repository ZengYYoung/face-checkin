# 基于华为云的人脸签到系统

云计算课程项目。手机端使用 Vue 3，后端使用 Spring Boot、MyBatis 和 MySQL，通过华为云 FRS 检测并搜索人脸。Nginx 在同一个 HTTPS 地址提供页面和 API。

## 手机使用

打开 [人脸签到系统](https://113.47.6.159/)。

1. 首次使用时，用姓名、学号和密码注册，并拍摄或上传一张本人标准照。照片支持 JPEG 或 PNG，最大 5 MiB。
2. 回到首页点击「拍照打卡」。同一部手机可以给不同人员打卡，每次根据现场照识别身份，结果显示脱敏姓名。
3. 登录后打开「考勤记录」。同一天第一次打卡后显示「待签退」，两次及以上打卡取最早时间为签到、最晚时间为签退，按北京时间计算。

登录后可以查看、更换或删除自己的标准照。删除标准照后历史记录仍可查询，重新录入后可以继续打卡。管理员还可以按学号管理人员照片库、按日期和学号查询考勤。

## 服务器启停

MySQL、Spring Boot 和 Nginx 已配置开机自启。平时打开网页即可使用，用完直接关闭网页。只有维护或暂停站点时才需要操作服务器。

从电脑登录 ECS：

```bash
ssh root@113.47.6.159
```

在 ECS 上启动和查看状态：

```bash
systemctl start mysql face-checkin nginx
systemctl is-active mysql face-checkin nginx
```

三个服务都应返回 `active`。也可以打开 [公网健康检查](https://113.47.6.159/api/v1/health)，预期返回 `{"status":"UP"}`，表示后端已连通 MySQL。

需要暂停整个站点时，在 ECS 上执行：

```bash
systemctl stop nginx face-checkin mysql
```

暂停后所有用户暂时无法访问，已保存的数据仍留在 ECS。

## 配置与更新

- ECS 运行配置位于 `/etc/face-checkin/face-checkin.env`，包括 MySQL、标准照目录和 FRS。配置项见 [环境变量模板](deploy/face-checkin.env.example)。
- 启用 FRS 时填入区域、项目 ID、人脸库名称及 AK/SK，并设置 `FACE_CHECKIN_FRS_ENABLED=true`。真实凭据保存在 ECS 上的配置文件中。
- 修改配置后执行 `systemctl restart face-checkin`。排查启动或 FRS 调用问题可以执行 `journalctl -u face-checkin -n 80 --no-pager`。
- 后端 JAR 部署在 `/opt/face-checkin/backend.jar`，应用启动时由 Flyway 执行数据库迁移。前端构建产物由 Nginx 从 `/var/www/face-checkin` 提供，MySQL 和后端只监听本机。

## 开发文档

- [后端启动、FRS 参数与部署](backend/README.md)
- [前端本地开发与构建](frontend/README.md)
- [REST API](docs/week1/REST-API.md)
- [系统设计](docs/week1/人脸签到系统简要设计.md)
