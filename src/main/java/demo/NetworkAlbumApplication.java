package demo;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @RestController @RequestMapping("/api")
public class NetworkAlbumApplication {
 private final JdbcTemplate db;private final Path uploads;
 public NetworkAlbumApplication(JdbcTemplate db,@Value("${app.upload-dir}")String dir)throws IOException{this.db=db;uploads=Path.of(dir).toAbsolutePath().normalize();Files.createDirectories(uploads);}
 public static void main(String[] args){SpringApplication.run(NetworkAlbumApplication.class,args);}
 private ResponseStatusException bad(String s){return new ResponseStatusException(HttpStatus.BAD_REQUEST,s);}
 private ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"没有访问权限");}
 private String text(Object x){String s=Objects.toString(x,"").trim();if(s.isEmpty())throw bad("请填写完整信息");return s;}
 private long id(Object x){return Long.parseLong(text(x));}
 private String visibility(Object x){String s=text(x);if(!Set.of("公开","私密").contains(s))throw bad("可见范围无效");return s;}
 private Map<String,Object> album(long id){return db.queryForMap("SELECT * FROM albums WHERE id=?",id);}
 private Map<String,Object> photo(long id){return db.queryForMap("SELECT p.*,a.owner_id,a.visibility album_visibility FROM photos p JOIN albums a ON a.id=p.album_id WHERE p.id=?",id);}
 private void owner(Map<String,Object> a,long user){if(((Number)a.get("owner_id")).longValue()!=user)throw denied();}
 private boolean canRead(Map<String,Object>p,Long user){if(user!=null&&((Number)p.get("owner_id")).longValue()==user)return true;if("公开".equals(p.get("visibility"))&&"公开".equals(p.get("album_visibility")))return true;if(user==null)return false;return db.queryForObject("SELECT COUNT(*) FROM photo_permissions WHERE photo_id=? AND user_id=?",Integer.class,p.get("id"),user)>0;}
 @PostMapping("/users/enter")public Map<String,Object>enter(@RequestBody Map<String,Object>b){String n=text(b.get("name"));db.update("INSERT INTO users(name) VALUES(?) ON DUPLICATE KEY UPDATE name=name",n);return db.queryForMap("SELECT * FROM users WHERE name=?",n);}
 @GetMapping("/users")public List<Map<String,Object>>users(){return db.queryForList("SELECT * FROM users ORDER BY id");}
 @GetMapping("/albums")public List<Map<String,Object>>albums(@RequestParam long user_id){return db.queryForList("SELECT a.*,u.name owner_name FROM albums a JOIN users u ON u.id=a.owner_id WHERE a.owner_id=? OR a.visibility='公开' OR EXISTS(SELECT 1 FROM photos p JOIN photo_permissions g ON g.photo_id=p.id WHERE p.album_id=a.id AND g.user_id=?) ORDER BY a.id DESC",user_id,user_id);}
 @GetMapping("/square")public List<Map<String,Object>>square(){return db.queryForList("SELECT a.*,u.name owner_name FROM albums a JOIN users u ON u.id=a.owner_id WHERE a.visibility='公开' ORDER BY a.id DESC");}
 @PostMapping("/albums")public Map<String,Object>createAlbum(@RequestBody Map<String,Object>b){long n=new SimpleJdbcInsert(db).withTableName("albums").usingGeneratedKeyColumns("id").executeAndReturnKey(Map.of("owner_id",id(b.get("user_id")),"title",text(b.get("title")),"description",text(b.get("description")),"visibility",visibility(b.get("visibility")))).longValue();return Map.of("id",n);}
 @PutMapping("/albums/{id}")public Map<String,Object>updateAlbum(@PathVariable long id,@RequestBody Map<String,Object>b){owner(album(id),id(b.get("user_id")));db.update("UPDATE albums SET title=?,description=?,visibility=? WHERE id=?",text(b.get("title")),text(b.get("description")),visibility(b.get("visibility")),id);return Map.of("ok",true);}
 @DeleteMapping("/albums/{id}")public Map<String,Object>deleteAlbum(@PathVariable long id,@RequestParam long user_id){owner(album(id),user_id);db.update("DELETE FROM albums WHERE id=?",id);return Map.of("ok",true);}
 @GetMapping("/albums/{id}/photos")public List<Map<String,Object>>photos(@PathVariable long id,@RequestParam(required=false)Long user_id){List<Map<String,Object>>out=new ArrayList<>();for(Map<String,Object>p:db.queryForList("SELECT p.id,p.album_id,p.title,p.caption,p.visibility,p.created_at,a.owner_id,a.visibility album_visibility FROM photos p JOIN albums a ON a.id=p.album_id WHERE p.album_id=? ORDER BY p.id DESC",id)){if(canRead(p,user_id))out.add(p);}return out;}
 @PostMapping(value="/photos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
 @Transactional public Map<String,Object>upload(@RequestParam long album_id,@RequestParam long user_id,@RequestParam String title,@RequestParam(defaultValue="")String caption,@RequestParam String visibility,@RequestParam("file")MultipartFile file)throws IOException{
  owner(album(album_id),user_id);String scope=visibility(visibility);if(file.isEmpty())throw bad("请选择图片");
  String format;try(ImageInputStream in=ImageIO.createImageInputStream(file.getInputStream())){if(in==null)throw bad("图片格式无效");Iterator<ImageReader>rs=ImageIO.getImageReaders(in);if(!rs.hasNext())throw bad("仅支持 PNG、JPEG 或 GIF");ImageReader r=rs.next();try{r.setInput(in);format=r.getFormatName().toLowerCase(Locale.ROOT);if(r.getWidth(0)>12000||r.getHeight(0)>12000)throw bad("图片尺寸过大");}finally{r.dispose();}} 
  String ext,mime;switch(format){case "jpeg","jpg"->{ext="jpg";mime="image/jpeg";}case "png"->{ext="png";mime="image/png";}case "gif"->{ext="gif";mime="image/gif";}default->throw bad("仅支持 PNG、JPEG 或 GIF");}
  String key=UUID.randomUUID()+"."+ext;Path path=uploads.resolve(key);Files.copy(file.getInputStream(),path);
  try{long n=new SimpleJdbcInsert(db).withTableName("photos").usingGeneratedKeyColumns("id").executeAndReturnKey(Map.of("album_id",album_id,"title",text(title),"caption",caption,"storage_key",key,"mime",mime,"visibility",scope)).longValue();return Map.of("id",n);}catch(RuntimeException e){Files.deleteIfExists(path);throw e;}
 }
 @GetMapping("/photos/{id}/image")public ResponseEntity<Resource>image(@PathVariable long id,@RequestParam(required=false)Long user_id)throws IOException{
  Map<String,Object>p=photo(id);if(!canRead(p,user_id))throw denied();String key=p.get("storage_key").toString();Resource r;
  if(Set.of("sample-landscape.svg","sample-morning.svg").contains(key))r=new ClassPathResource("samples/"+key);
  else{Path f=uploads.resolve(key).normalize();if(!f.getParent().equals(uploads)||!Files.isRegularFile(f))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"图片不存在");r=new FileSystemResource(f);}
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").contentType(MediaType.parseMediaType(p.get("mime").toString())).body(r);
 }
 @PutMapping("/photos/{id}")public Map<String,Object>updatePhoto(@PathVariable long id,@RequestBody Map<String,Object>b){owner(photo(id),id(b.get("user_id")));db.update("UPDATE photos SET title=?,caption=?,visibility=? WHERE id=?",text(b.get("title")),Objects.toString(b.get("caption"),""),visibility(b.get("visibility")),id);return Map.of("ok",true);}
 @DeleteMapping("/photos/{id}")public Map<String,Object>deletePhoto(@PathVariable long id,@RequestParam long user_id)throws IOException{Map<String,Object>p=photo(id);owner(p,user_id);String key=p.get("storage_key").toString();db.update("DELETE FROM photos WHERE id=?",id);if(!key.startsWith("sample-")){Path f=uploads.resolve(key).normalize();if(f.getParent().equals(uploads))Files.deleteIfExists(f);}return Map.of("ok",true);}
 @PostMapping("/photos/{id}/permissions")public Map<String,Object>grant(@PathVariable long id,@RequestBody Map<String,Object>b){owner(photo(id),id(b.get("owner_id")));long user=id(b.get("user_id"));if(Boolean.FALSE.equals(b.get("allow")))db.update("DELETE FROM photo_permissions WHERE photo_id=? AND user_id=?",id,user);else db.update("INSERT INTO photo_permissions(photo_id,user_id) VALUES(?,?) ON DUPLICATE KEY UPDATE user_id=user_id",id,user);return Map.of("ok",true);}
 @PostMapping("/favorites/{album}")public Map<String,Object>favorite(@PathVariable long album,@RequestBody Map<String,Object>b){long user=id(b.get("user_id"));Map<String,Object>a=album(album);if(!"公开".equals(a.get("visibility"))&&((Number)a.get("owner_id")).longValue()!=user)throw denied();int n=db.update("DELETE FROM favorites WHERE user_id=? AND album_id=?",user,album);if(n==0)db.update("INSERT INTO favorites(user_id,album_id) VALUES(?,?)",user,album);return Map.of("favorite",n==0);}
 @GetMapping("/favorites/{user}")public List<Map<String,Object>>favorites(@PathVariable long user){return db.queryForList("SELECT a.* FROM favorites f JOIN albums a ON a.id=f.album_id WHERE f.user_id=? ORDER BY f.id DESC",user);}
 @PostMapping("/appeals")public Map<String,Object>appeal(@RequestBody Map<String,Object>b){long photo=id(b.get("photo_id")),user=id(b.get("user_id"));Map<String,Object>p=photo(photo);if(canRead(p,user))throw bad("当前用户已有访问权限");db.update("INSERT INTO appeals(photo_id,user_id,reason,status,review_note) VALUES(?,?,?,'待审核','')",photo,user,text(b.get("reason")));return Map.of("ok",true);}
 @GetMapping("/appeals/{user}")public List<Map<String,Object>>appeals(@PathVariable long user){return db.queryForList("SELECT e.*,p.title photo_title,a.owner_id FROM appeals e JOIN photos p ON p.id=e.photo_id JOIN albums a ON a.id=p.album_id WHERE e.user_id=? OR a.owner_id=? ORDER BY e.id DESC",user,user);}
 @PutMapping("/appeals/{id}")@Transactional public Map<String,Object>review(@PathVariable long id,@RequestBody Map<String,Object>b){Map<String,Object>e=db.queryForMap("SELECT e.*,a.owner_id FROM appeals e JOIN photos p ON p.id=e.photo_id JOIN albums a ON a.id=p.album_id WHERE e.id=? FOR UPDATE",id);owner(e,id(b.get("owner_id")));String status=text(b.get("status"));if(!Set.of("已通过","已驳回").contains(status)||!"待审核".equals(e.get("status")))throw bad("申诉状态无效");db.update("UPDATE appeals SET status=?,review_note=? WHERE id=?",status,Objects.toString(b.get("note"),""),id);if(status.equals("已通过"))db.update("INSERT INTO photo_permissions(photo_id,user_id) VALUES(?,?) ON DUPLICATE KEY UPDATE user_id=user_id",e.get("photo_id"),e.get("user_id"));return Map.of("ok",true);}
}
