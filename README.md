# 网络相册管理系统

Spring Boot 3 + Vue 3 + MySQL 实现相册、照片上传、广场、收藏、访问授权和申诉。

准备 JDK 17、Maven、MySQL 8。默认连接 localhost:3306 的 network_album 数据库（root/123456）。可设置 DB_URL、DB_USER、DB_PASSWORD、UPLOAD_DIR。执行 `mvn spring-boot:run` 后访问 http://localhost:8112 。

默认演示用户为“体验用户”，切换至“相册主人”可管理示例私密相册。上传文件保存在 uploads 目录。Vue 3 从 CDN 加载。

详见 [设计文档](设计文档.md) 与 [操作说明](操作说明.md)。身份仅以昵称模拟，适用于本地演示。
