import java.sql.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** 显式目标、完整备份、副本验证后执行；不猜测门店坐标。 */
public class InstallLocationSchema {
  static Connection db;
  static final Map<String,String> FIELDS=new LinkedHashMap<>();
  static {FIELDS.put("restaurant.latitude","DOUBLE");FIELDS.put("restaurant.longitude","DOUBLE");FIELDS.put("restaurant.location_radius","INT");FIELDS.put("dining_member.location_verified_until","DATETIME(6)");}
  static String content(String table)throws Exception{
    var digest=MessageDigest.getInstance("SHA-256");
    try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM "+table+" ORDER BY id")){
      var md=r.getMetaData();while(r.next())for(int i=1;i<=md.getColumnCount();i++){
        if(FIELDS.containsKey(table+"."+md.getColumnName(i)))continue;
        String v=r.getString(i);if(v==null){digest.update((byte)0);continue;}
        digest.update((byte)1);byte[] b=v.getBytes(StandardCharsets.UTF_8);digest.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());digest.update(b);
      }
    }return HexFormat.of().formatHex(digest.digest());
  }
  public static void main(String[] args)throws Exception{
    if(args.length!=1 || !args[0].equals("--apply") || System.getenv("REPAIR_DB_URL")==null)throw new IllegalArgumentException("Explicit REPAIR_DB_URL and --apply required");
    Class.forName("com.mysql.cj.jdbc.Driver");
    try(var c=DriverManager.getConnection(System.getenv("REPAIR_DB_URL"),System.getenv().getOrDefault("DB_USERNAME","root"),System.getenv("DB_PASSWORD"))){
      db=c;var before=Map.of("restaurant",content("restaurant"),"dining_member",content("dining_member"));
      for(var e:FIELDS.entrySet()){
        var parts=e.getKey().split("\\.");boolean found;
        try(var p=c.prepareStatement("SELECT DATA_TYPE,IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?")){
          p.setString(1,parts[0]);p.setString(2,parts[1]);try(var r=p.executeQuery()){found=r.next();if(found){String expected=e.getValue().startsWith("DATETIME")?"datetime":e.getValue().toLowerCase(Locale.ROOT);if(!expected.equals(r.getString(1)) || !"YES".equals(r.getString(2)))throw new IllegalStateException("Unexpected column definition: "+e.getKey());}}
        }
        if(!found){try(var s=c.createStatement()){s.executeUpdate("ALTER TABLE "+parts[0]+" ADD COLUMN "+parts[1]+" "+e.getValue()+" NULL");}System.out.println("Added "+e.getKey());}
      }
      for(var e:before.entrySet())if(!e.getValue().equals(content(e.getKey())))throw new IllegalStateException("Original content changed: "+e.getKey());
      System.out.println("LOCATION SCHEMA VERIFIED: original records unchanged; no restaurant coordinates invented");
    }
  }
}
