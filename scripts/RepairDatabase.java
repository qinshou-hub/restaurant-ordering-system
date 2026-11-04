import java.sql.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** 一次性现场修复工具：先完整备份并在副本执行。密码仅从环境读取。 */
public class RepairDatabase {
  static Connection db;
  static long count(String sql) throws Exception {try(var s=db.createStatement();var r=s.executeQuery(sql)){r.next();return r.getLong(1);}}
  static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
  static void execute(String sql) throws Exception {try(var s=db.createStatement()){s.executeUpdate(sql);}}
  static void checkZero(String sql,String label)throws Exception{require(count(sql)==0,"Preflight failed: "+label);}
  static List<String> index(String table,String name)throws Exception{
    var result=new ArrayList<String>();
    try(var p=db.prepareStatement("SELECT COLUMN_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND INDEX_NAME=? ORDER BY SEQ_IN_INDEX")){
      p.setString(1,table);p.setString(2,name);try(var r=p.executeQuery()){while(r.next())result.add(r.getString(1));}
    }return result;
  }
  static void addIndex(String table,String name,boolean unique,String... columns)throws Exception{
    var existing=index(table,name);
    if(existing.equals(List.of(columns))){
      require((count("SELECT MIN(NON_UNIQUE) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='"+table+"' AND INDEX_NAME='"+name+"'")==0)==unique,"Unexpected uniqueness: "+name);return;
    }
    require(existing.isEmpty(),"Unexpected existing index: "+name);
    execute("ALTER TABLE "+table+" ADD "+(unique?"UNIQUE ":"")+"INDEX "+name+"("+String.join(",",columns)+")");
    System.out.println("Added index: "+name);
  }
  static String fingerprint(String table,boolean excludeScope,long maxId)throws Exception {
    var hash=MessageDigest.getInstance("SHA-256");
    String order=table.equals("dining_line_option")?"line_id,option_position":"id";
    try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM "+table+(maxId<0?"":" WHERE id<="+maxId)+" ORDER BY "+order)){
      var md=r.getMetaData();while(r.next())for(int i=1;i<=md.getColumnCount();i++){
        if(excludeScope && md.getColumnName(i).equals("restaurant_id"))continue;
        String v=r.getString(i);
        if(v==null){hash.update((byte)0);continue;}
        hash.update((byte)1);byte[] bytes=v.getBytes(StandardCharsets.UTF_8);
        hash.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());hash.update(bytes);
      }
    }return HexFormat.of().formatHex(hash.digest());
  }
  static void fk(String table,String column,String parent,String name)throws Exception{
    checkZero("SELECT COUNT(*) FROM "+table+" c LEFT JOIN "+parent+" p ON p.id=c."+column+" WHERE c."+column+" IS NOT NULL AND p.id IS NULL",name+" orphan references");
    try(var p=db.prepareStatement("SELECT REFERENCED_TABLE_NAME,REFERENCED_COLUMN_NAME FROM information_schema.KEY_COLUMN_USAGE WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=? AND REFERENCED_TABLE_NAME IS NOT NULL")){
      p.setString(1,table);p.setString(2,column);try(var r=p.executeQuery()){if(r.next()){require(parent.equals(r.getString(1))&&"id".equals(r.getString(2)),"Unexpected FK: "+table+"."+column);return;}}
    }
    execute("ALTER TABLE "+table+" ADD CONSTRAINT "+name+" FOREIGN KEY("+column+") REFERENCES "+parent+"(id)");
    System.out.println("Added FK: "+name);
  }
  public static void main(String[] args)throws Exception{
    require(args.length==1 && args[0].equals("--apply"),"Explicit --apply required; no changes made");
    String url=System.getenv("REPAIR_DB_URL");require(url!=null,"REPAIR_DB_URL required; no fallback database");
    Class.forName("com.mysql.cj.jdbc.Driver");
    try(var connection=DriverManager.getConnection(url,System.getenv().getOrDefault("DB_USERNAME","root"),System.getenv("DB_PASSWORD"))){
      db=connection;
      require(db.getMetaData().getDatabaseMajorVersion()>=8,"MySQL8+ required");
      // 整体预检；DDL自动提交，先排除已知数据问题，失败不做自动删除或猜测归属。
      checkZero("SELECT COUNT(*) FROM users WHERE openid IS NULL OR TRIM(openid)=''","empty openid");
      checkZero("SELECT COUNT(*) FROM (SELECT openid FROM users GROUP BY openid HAVING COUNT(*)>1)x","duplicate openid");
      checkZero("SELECT COUNT(*) FROM (SELECT restaurant_id,user_id,client_request_id FROM orders WHERE client_request_id IS NOT NULL GROUP BY restaurant_id,user_id,client_request_id HAVING COUNT(*)>1)x","duplicate requests");
      checkZero("SELECT COUNT(*) FROM dining_line WHERE quantity<=0 OR returned_quantity<0 OR returned_quantity>quantity","invalid quantities");
      checkZero("SELECT COUNT(*) FROM (SELECT active_dining_bill_id FROM restaurant_table WHERE active_dining_bill_id IS NOT NULL GROUP BY active_dining_bill_id HAVING COUNT(*)>1)x","duplicate bill pointers");
      long[] before=new long[4];String[] owned={"category","dish","orders","restaurant_table"};
      boolean legacy=false;
      var fingerprints=new LinkedHashMap<String,String>();
      var limits=new HashMap<String,Long>();
      for(String t:List.of("audit_log","category","dining_batch","dining_bill","dining_command","dining_line","dining_line_option","dining_member","dish","dish_image","dish_package_group","dish_package_option","order_item","order_item_option","orders","restaurant","restaurant_config","restaurant_table","users")){
        long max=Set.of("restaurant","restaurant_config").contains(t)?count("SELECT COALESCE(MAX(id),0) FROM "+t):-1;
        limits.put(t,max);fingerprints.put(t,fingerprint(t,Arrays.asList(owned).contains(t),max));
      }
      for(int i=0;i<owned.length;i++){
        before[i]=count("SELECT COUNT(*) FROM "+owned[i]);
        legacy|=count("SELECT COUNT(*) FROM "+owned[i]+" WHERE restaurant_id=0")>0;
        checkZero("SELECT COUNT(*) FROM "+owned[i]+" c LEFT JOIN restaurant p ON p.id=c.restaurant_id WHERE p.id IS NULL AND c.restaurant_id<>0",owned[i]+" unknown nonzero restaurant");
      }
      if(legacy){
        require(count("SELECT COUNT(*) FROM restaurant WHERE id=0")==0,"0 is an actual restaurant; stop");
        db.setAutoCommit(false);
        try{
          long target;
          try(var p=db.prepareStatement("INSERT INTO restaurant(name,status,create_time) VALUES('历史数据测试餐厅',1,NOW(6))",Statement.RETURN_GENERATED_KEYS)){
            p.executeUpdate();try(var r=p.getGeneratedKeys()){require(r.next(),"No generated restaurant ID");target=r.getLong(1);}
          }
          execute("INSERT INTO restaurant_config(id,order_mode) VALUES("+target+",0)");
          for(String t:owned){long n=count("SELECT COUNT(*) FROM "+t+" WHERE restaurant_id=0");execute("UPDATE "+t+" SET restaurant_id="+target+" WHERE restaurant_id=0");System.out.println("Moved "+t+" rows="+n);}
          for(int i=0;i<owned.length;i++)require(before[i]==count("SELECT COUNT(*) FROM "+owned[i]),"Row count changed: "+owned[i]);
          db.commit();System.out.println("Created historical test restaurant id="+target);
        }catch(Exception e){db.rollback();throw e;}finally{db.setAutoCommit(true);}
      }
      var key=index("orders","uk_orders_user_client_request");
      // 旧幂等索引同时支撑订单user_id外键。先提供替代索引，才能安全替换旧唯一键。
      addIndex("orders","idx_orders_user_fk",false,"user_id");
      if(key.equals(List.of("user_id","client_request_id")))execute("ALTER TABLE orders DROP INDEX uk_orders_user_client_request, ADD CONSTRAINT uk_orders_user_client_request UNIQUE(restaurant_id,user_id,client_request_id)");
      else require(key.equals(List.of("restaurant_id","user_id","client_request_id")),"Unexpected order idempotency index");
      addIndex("users","uk_users_openid",true,"openid");
      if(count("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='users' AND COLUMN_NAME='openid' AND IS_NULLABLE='YES'")>0)
        execute("ALTER TABLE users MODIFY COLUMN openid VARCHAR(255) NOT NULL");
      if(count("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='restaurant_config' AND COLUMN_NAME='id' AND EXTRA LIKE '%auto_increment%'")>0)
        execute("ALTER TABLE restaurant_config MODIFY COLUMN id BIGINT NOT NULL");
      for(String t:owned)fk(t,"restaurant_id","restaurant","fk_"+t+"_restaurant");
      fk("users","restaurant_id","restaurant","fk_users_restaurant");
      fk("restaurant_config","id","restaurant","fk_config_restaurant");
      fk("dining_bill","restaurant_id","restaurant","fk_dining_restaurant");
      fk("dining_bill","table_id","restaurant_table","fk_dining_table");
      fk("dining_member","bill_id","dining_bill","fk_dining_member_bill");
      fk("dining_member","user_id","users","fk_dining_member_user");
      fk("dining_batch","submitted_by","users","fk_dining_batch_user");
      fk("dining_command","bill_id","dining_bill","fk_dining_command_bill");
      addIndex("restaurant_table","uk_active_dining",true,"active_dining_bill_id");
      fk("restaurant_table","active_dining_bill_id","dining_bill","fk_table_active_dining");
      if(count("SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME='dining_line' AND CONSTRAINT_NAME='chk_dining_quantities'")==0)
        execute("ALTER TABLE dining_line ADD CONSTRAINT chk_dining_quantities CHECK(quantity>0 AND returned_quantity>=0 AND returned_quantity<=quantity)");
      addIndex("category","idx_category_restaurant_sort",false,"restaurant_id","sort_order","id");
      addIndex("dish","idx_dish_restaurant_status",false,"restaurant_id","status","id");
      addIndex("orders","idx_orders_restaurant_status",false,"restaurant_id","status","id");
      addIndex("orders","idx_orders_restaurant_user",false,"restaurant_id","user_id","id");
      addIndex("audit_log","idx_audit_restaurant_time",false,"restaurant_id","occurred_at","id");
      addIndex("dining_bill","idx_dining_active",false,"restaurant_id","state","id");
      addIndex("dining_bill","idx_dining_opened",false,"restaurant_id","opened_at","id");
      addIndex("dining_bill","idx_dining_settled",false,"restaurant_id","settled_at","id");
      addIndex("dining_member","idx_dining_member_user",false,"user_id","bill_id");
      addIndex("dining_batch","idx_dining_batch_bill",false,"bill_id","batch_number","id");
      addIndex("dining_line","idx_dining_line_dish",false,"dish_id","batch_id");
      for(int i=0;i<owned.length;i++)require(before[i]==count("SELECT COUNT(*) FROM "+owned[i]),"Unexpected final row count");
      for(var e:fingerprints.entrySet())require(e.getValue().equals(fingerprint(e.getKey(),Arrays.asList(owned).contains(e.getKey()),limits.get(e.getKey()))),"Business content changed unexpectedly: "+e.getKey());
      System.out.println("REPAIR VERIFIED: all original business row counts retained; unassigned accounts unchanged");
      System.out.println("CONTENT VERIFIED: original content unchanged across 19 tables except approved legacy restaurant reassignment");
    }
  }
}
