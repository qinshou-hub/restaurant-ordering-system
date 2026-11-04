import java.sql.*;

/** 一次性、固定目标的本机测试绑定。不得作为公开接口或启动任务。 */
public class BindDiningTestUser {
  public static void main(String[] args) throws Exception {
    if(args.length!=1 || !"--apply".equals(args[0]))throw new IllegalArgumentException("--apply required");
    String url=System.getenv("REPAIR_DB_URL");
    if(url==null || !url.startsWith("jdbc:mysql://127.0.0.1:3306/restaurant_ordering?"))
      throw new IllegalArgumentException("Explicit local test database required");
    try(var c=DriverManager.getConnection(url,System.getenv().getOrDefault("DB_USERNAME","root"),System.getenv("DB_PASSWORD"))){
      c.setAutoCommit(false);
      try(var s=c.createStatement()){
        s.execute("SET time_zone='+00:00'");
        try(var r=s.executeQuery("SELECT u.id FROM users u JOIN restaurant r ON r.id=1 JOIN restaurant_config cfg ON cfg.id=r.id JOIN restaurant_table t ON t.id=5 AND t.restaurant_id=r.id JOIN dining_bill b ON b.id=t.active_dining_bill_id AND b.restaurant_id=r.id AND b.table_id=t.id WHERE u.id=13 AND u.role=0 AND u.openid='miniapp_mock_customer_001' AND r.name='渔耕记' AND r.status=1 AND cfg.order_mode=0 AND t.table_code='A01' AND t.table_name='大厅一号桌' AND t.status=1 AND b.id=1 AND b.state='OPEN' FOR UPDATE")){
          if(!r.next())throw new IllegalStateException("Target changed; no binding applied");
        }
        try(var r=s.executeQuery("SELECT id FROM dining_member WHERE bill_id=1 AND user_id=13 FOR UPDATE")){
          if(r.next())throw new IllegalStateException("Already bound; refusing to overwrite existing grant");
        }
        if(s.executeUpdate("INSERT INTO dining_member(bill_id,user_id,location_verified_until) VALUES(1,13,UTC_TIMESTAMP(6)+INTERVAL 4 HOUR)")!=1)
          throw new IllegalStateException("Unexpected insert count");
        s.executeUpdate("INSERT INTO audit_log(action,actor_id,actor_name,actor_role,object_id,object_name,object_type,occurred_at,summary,restaurant_id) VALUES('测试人工入桌',13,'小程序测试顾客',0,1,'堂食账单 #1 · A01','堂食账单',UTC_TIMESTAMP(6)+INTERVAL 8 HOUR,'用户明确授权：测试账号人工绑定渔耕记大厅一号桌；未采集真实位置，临时有效4小时；非真实定位核验',1)");
        c.commit();
        try(var r=s.executeQuery("SELECT id,bill_id,user_id,location_verified_until+INTERVAL 8 HOUR AS expires_beijing FROM dining_member WHERE bill_id=1 AND user_id=13")){
          r.next();System.out.println("BOUND member="+r.getLong(1)+" user="+r.getLong(3)+" bill="+r.getLong(2)+" expires(Beijing)="+r.getString(4));
        }
      }catch(Exception e){c.rollback();throw e;}
    }
  }
}
