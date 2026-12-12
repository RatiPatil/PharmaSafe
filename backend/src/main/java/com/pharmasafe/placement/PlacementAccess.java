package com.pharmasafe.placement;
import com.pharmasafe.entity.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
@Transactional(readOnly=true)
public class PlacementAccess {
  private final JdbcTemplate db;
  public PlacementAccess(JdbcTemplate db){this.db=db;}
  public boolean enabled(User user){
    String query=switch(user.getRole()){
      case "ROLE_PLACEMENT_OFFICER" -> "SELECT count(*) FROM placement_officers p JOIN edu_colleges c ON c.id=p.college_id WHERE p.user_id=? AND p.active AND c.active";
      case "ROLE_RECRUITER" -> "SELECT count(*) FROM placement_recruiters p JOIN placement_companies c ON c.id=p.company_id WHERE p.user_id=? AND p.active AND c.status='VERIFIED' AND c.college_owner_id IS NULL";
      default -> null;
    };
    return query==null||db.queryForObject(query,Long.class,user.getId())>0;
  }
}
