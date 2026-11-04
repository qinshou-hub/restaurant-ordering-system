import java.sql.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** 仅显式维护执行，不升级任何账号，不改变历史批次状态。 */
public class InstallStaffSchema {
  static final Map<String,String> FIELDS=new LinkedHashMap<>();
  static {
    FIELDS.put("users.staff_role","VARCHAR(20)");
    FIELDS.put("users.staff_enabled","BIT");FIELDS.put("users.staff_manage_delegated","BIT");
    FIELDS.put("dining_batch.confirmed_at","DATETIME(6)");FIELDS.put("dining_batch.ready_at","DATETIME(6)");
    FIELDS.put("dining_batch.kitchen_acknowledged_returns","INT");
  }
  static String digest(Connection c,String table)throws Exception {
    var hash=MessageDigest.getInstance("SHA-256");
    try(var s=c.createStatement();var r=s.executeQuery("SELECT * FROM "+table+" ORDER BY id")){
      var md=r.getMetaData();while(r.next())for(int i=1;i<=md.getColumnCount();i++){
        if(FIELDS.containsKey(table+"."+md.getColumnName(i)))continue;
        String v=r.getString(i);if(v==null){hash.update((byte)0);continue;}
        byte[] b=v.getBytes(StandardCharsets.UTF_8);hash.update((byte)1);hash.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());hash.update(b);
      }
    }return HexFormat.of().formatHex(hash.digest());
  }
  public static void main(String[] args)throws Exception {
    if(args.length!=1 || !args[0].equals("--apply"))throw new IllegalArgumentException("--apply required");
    String url=System.getenv("REPAIR_DB_URL");
    if(url==null || !url.startsWith("jdbc:mysql://127.0.0.1:3306/restaurant_ordering?"))throw new IllegalArgumentException("Explicit local database required");
    try(var c=DriverManager.getConnection(url,System.getenv().getOrDefault("DB_USERNAME","root"),System.getenv("DB_PASSWORD"))){
      var before=Map.of("users",digest(c,"users"),"dining_batch",digest(c,"dining_batch"));
      for(var e:FIELDS.entrySet()){
        var parts=e.getKey().split("\\.");boolean exists;boolean normalizeRole=false;
        try(var p=c.prepareStatement("SELECT DATA_TYPE,IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?")){
          p.setString(1,parts[0]);p.setString(2,parts[1]);try(var r=p.executeQuery()){exists=r.next();if(exists){String expected=e.getValue().startsWith("VARCHAR")?"varchar":e.getValue().startsWith("DATETIME")?"datetime":e.getValue().toLowerCase(Locale.ROOT);normalizeRole=e.getKey().equals("users.staff_role") && "enum".equals(r.getString(1));if((!expected.equals(r.getString(1)) && !normalizeRole) || !"YES".equals(r.getString(2)))throw new IllegalStateException("Unexpected existing field "+e.getKey());}}
        }
        if(normalizeRole){try(var s=c.createStatement()){s.executeUpdate("ALTER TABLE users MODIFY COLUMN staff_role VARCHAR(20) NULL");}System.out.println("Normalized users.staff_role to VARCHAR(20)");}
        if(!exists){try(var s=c.createStatement()){s.executeUpdate("ALTER TABLE "+parts[0]+" ADD COLUMN "+parts[1]+" "+e.getValue()+" NULL");}System.out.println("Added "+e.getKey());}
      }
      for(var e:before.entrySet())if(!e.getValue().equals(digest(c,e.getKey())))throw new IllegalStateException("Original fields changed: "+e.getKey());
      System.out.println("STAFF SCHEMA VERIFIED: original user and batch data unchanged; no automatic role promotion");
    }
  }
}
