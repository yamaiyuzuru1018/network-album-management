INSERT IGNORE INTO users(id,name) VALUES(1,'体验用户'),(2,'相册主人');
INSERT IGNORE INTO albums(id,owner_id,title,description,visibility) VALUES(1,2,'山间风景','示例公开相册','公开'),(2,2,'私密作品','示例权限相册','私密');
INSERT IGNORE INTO photos(id,album_id,title,caption,storage_key,mime,visibility) VALUES(1,1,'日落山峦','原创示例插画','sample-landscape.svg','image/svg+xml','公开'),(2,2,'山间晨光','权限演示图片','sample-morning.svg','image/svg+xml','私密');
