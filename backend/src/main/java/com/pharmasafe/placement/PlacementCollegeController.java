package com.pharmasafe.placement;
import jakarta.validation.Valid;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/placement/college")
public class PlacementCollegeController {
 private final PlacementCredentials credentials;private final PlacementService placement;
 public PlacementCollegeController(PlacementCredentials credentials,PlacementService placement){this.credentials=credentials;this.placement=placement;}
 @GetMapping("/students") public List<Map<String,Object>> students(Authentication a,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="0") int page){if(search.length()>100)throw new IllegalArgumentException("Search too long");return credentials.directory(a.getName(),search,page);}
 @GetMapping("/students/{id}") public Map<String,Object> student(Authentication a,@PathVariable long id){return credentials.student(a.getName(),id);}
 @PostMapping("/students/{id}/issue") public org.springframework.http.ResponseEntity<Map<String,Object>> issue(Authentication a,@PathVariable long id){return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(credentials.issue(a.getName(),id));}
 @PostMapping("/students/{id}/revoke") public Map<String,Boolean> revoke(Authentication a,@PathVariable long id){credentials.revoke(a.getName(),id);return Map.of("success",true);}
 @PostMapping("/companies") public Map<String,Long> company(Authentication a,@Valid @RequestBody PlacementService.CompanyInput d){return Map.of("id",placement.createCollegeCompany(a.getName(),d));}
 @PostMapping("/jobs") public Map<String,Long> job(Authentication a,@Valid @RequestBody PlacementService.CollegeJobInput d){return Map.of("id",placement.createCollegeJob(a.getName(),d));}
}
