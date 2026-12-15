package com.pharmasafe.placement;

import com.pharmasafe.repository.UserRepository;
import com.pharmasafe.education.EducationAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/education/recruitment-companies")
public class CompanyRegistryController {
  private final PlacementService placement;
  private final JdbcTemplate db;
  private final UserRepository users;
  private final EducationAccess access;
  public CompanyRegistryController(PlacementService placement,JdbcTemplate db,UserRepository users,EducationAccess access){
    this.placement=placement;this.db=db;this.users=users;this.access=access;
  }
  public record Input(@NotBlank @Size(max=180) String name,@NotBlank @Size(max=1000) String address,
    @NotBlank @Size(max=180) String hrName,@NotBlank @Email @Size(max=254) String hrEmail,
    @NotBlank @Pattern(regexp="[+0-9 ()-]{7,40}") String hrPhone,@NotBlank @Size(max=500) String website,
    @NotBlank @Size(max=3000) String description,@NotBlank @Size(max=4000) String recruitmentDetails,
    @NotBlank @Size(max=3000) String eligibility,@NotBlank @Size(max=3000) String hiringInformation,
    @NotEmpty @Size(max=100) Set<@Positive Long> collegeIds,@NotEmpty @Size(max=7) Set<String> domains){}
  public record Export(@Size(max=1000) Set<@Positive Long> ids,boolean all){}
  private com.pharmasafe.entity.User actor(Authentication authentication){
    var u=users.findByUsername(authentication.getName()).orElseThrow(()->new AccessDeniedException("Account unavailable"));
    if(!u.isEnabled()||u.isLocked()||!u.isApproved()||!Set.of("ROLE_ADMIN","ROLE_COLLEGE_ADMIN","ROLE_DOMAIN_ADMIN").contains(u.getRole())||!access.enabled(u))throw new AccessDeniedException("Company registry is restricted");
    return u;
  }
  private void admin(Authentication authentication){if(!"ROLE_ADMIN".equals(actor(authentication).getRole()))throw new AccessDeniedException("Super Admin required");}
  @GetMapping @Transactional(readOnly=true)
  public List<Map<String,Object>> list(Authentication authentication){
    var user=actor(authentication);
    String sql="SELECT c.id,c.name,c.website,c.description,c.status,c.college_owner_id,d.address,d.hr_name,d.hr_email,d.hr_phone,d.recruitment_details,d.eligibility,d.hiring_information FROM placement_companies c LEFT JOIN placement_company_details d ON d.company_id=c.id";
    var rows=switch(user.getRole()){
      case "ROLE_ADMIN" -> db.queryForList(sql+" ORDER BY c.name,c.id");
      case "ROLE_COLLEGE_ADMIN" -> db.queryForList(sql+" WHERE EXISTS(SELECT 1 FROM placement_company_colleges x JOIN edu_college_admins a ON a.college_id=x.college_id JOIN edu_colleges ec ON ec.id=x.college_id WHERE x.company_id=c.id AND a.user_id=? AND a.active AND ec.active) ORDER BY c.name,c.id",user.getId());
      default -> db.queryForList(sql+" WHERE EXISTS(SELECT 1 FROM placement_company_domains x JOIN edu_domain_admins a ON (a.domain=x.domain OR a.domain IS NULL) WHERE x.company_id=c.id AND a.user_id=? AND a.active) ORDER BY c.name,c.id",user.getId());
    };
    for(var r:rows){
      long id=((Number)r.get("id")).longValue();
      // College names are restricted to the requesting college for College Admin.
      r.put("colleges",user.getRole().equals("ROLE_COLLEGE_ADMIN")?db.queryForList("SELECT ec.name FROM placement_company_colleges x JOIN edu_colleges ec ON ec.id=x.college_id JOIN edu_college_admins a ON a.college_id=ec.id WHERE x.company_id=? AND a.user_id=? AND a.active AND ec.active ORDER BY ec.name",String.class,id,user.getId()):db.queryForList("SELECT ec.name FROM placement_company_colleges x JOIN edu_colleges ec ON ec.id=x.college_id WHERE x.company_id=? ORDER BY ec.name",String.class,id));
      r.put("domains",db.queryForList("SELECT domain FROM placement_company_domains WHERE company_id=? ORDER BY domain",String.class,id));
    }
    return rows;
  }
  @PostMapping @Transactional
  public Map<String,Long> create(Authentication authentication,@Valid @RequestBody Input d){
    admin(authentication);
    for(long college:d.collegeIds)placement.one("SELECT id FROM edu_colleges WHERE id=? AND active",college);
    for(String domain:d.domains)placement.one("SELECT code FROM workspace_roles WHERE code=?",domain);
    long id=placement.createCompany(authentication.getName(),new PlacementService.CompanyInput(d.name,d.website,d.description));
    db.update("INSERT INTO placement_company_details(company_id,address,hr_name,hr_email,hr_phone,recruitment_details,eligibility,hiring_information) VALUES(?,?,?,?,?,?,?,?)",id,d.address.trim(),d.hrName.trim(),d.hrEmail.trim(),d.hrPhone.trim(),d.recruitmentDetails.trim(),d.eligibility.trim(),d.hiringInformation.trim());
    for(long college:d.collegeIds)db.update("INSERT INTO placement_company_colleges(company_id,college_id) VALUES(?,?)",id,college);
    for(String domain:d.domains)db.update("INSERT INTO placement_company_domains(company_id,domain) VALUES(?,?)",id,domain);
    return Map.of("id",id);
  }
  @PostMapping("/pdf") @Transactional(readOnly=true)
  public ResponseEntity<byte[]> pdf(Authentication authentication,@Valid @RequestBody Export d)throws IOException{
    admin(authentication);var rows=list(authentication);
    if(!d.all&&(d.ids==null||d.ids.isEmpty()))throw new IllegalArgumentException("Select companies to export");
    if(!d.all){var found=rows.stream().map(r->((Number)r.get("id")).longValue()).toList();if(!found.containsAll(d.ids))throw new IllegalArgumentException("Unknown company selection");rows=rows.stream().filter(r->d.ids.contains(((Number)r.get("id")).longValue())).toList();}
    if(rows.isEmpty())throw new IllegalArgumentException("No companies to export");
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=pharmasafe-company-register.pdf").cacheControl(CacheControl.noStore()).body(CompanyRegisterPdf.render(rows));
  }
}
