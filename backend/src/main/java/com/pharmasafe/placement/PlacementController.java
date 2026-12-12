package com.pharmasafe.placement;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/placement")
public class PlacementController {
  private final PlacementService p;
  public PlacementController(PlacementService p){this.p=p;}
  @GetMapping("/overview") public Map<String,Object> overview(Authentication a){return p.overview(a.getName());}
  @PostMapping("/companies") public Map<String,Long> company(Authentication a,@Valid @RequestBody PlacementService.CompanyInput d){return Map.of("id",p.createCompany(a.getName(),d));}
  @PostMapping("/companies/{id}/verify") public Map<String,Boolean> verify(Authentication a,@PathVariable long id){p.verify(a.getName(),id);return Map.of("success",true);}
  @PostMapping("/companies/{id}/suspend") public Map<String,Boolean> suspend(Authentication a,@PathVariable long id){p.suspendCompany(a.getName(),id);return Map.of("success",true);}
  @PostMapping("/accounts/{id}/disable") public Map<String,Boolean> disable(Authentication a,@PathVariable long id){p.disableAccount(a.getName(),id);return Map.of("success",true);}
  @PostMapping("/accounts") public Map<String,Long> account(Authentication a,@Valid @RequestBody PlacementService.AccountInput d){return Map.of("id",p.createAccount(a.getName(),d));}
  @PostMapping("/jobs") public Map<String,Long> job(Authentication a,@Valid @RequestBody PlacementService.JobInput d){return Map.of("id",p.createJob(a.getName(),d));}
  @PostMapping("/jobs/{id}/close") public Map<String,Boolean> close(Authentication a,@PathVariable long id){p.closeJob(a.getName(),id);return Map.of("success",true);}
  @PostMapping("/jobs/{id}/apply") public Map<String,Long> apply(Authentication a,@PathVariable long id,@Valid @RequestBody PlacementService.ApplyInput d){return Map.of("id",p.apply(a.getName(),id,d));}
  @PostMapping("/applications/{id}/withdraw") public Map<String,Boolean> withdraw(Authentication a,@PathVariable long id){p.withdraw(a.getName(),id);return Map.of("success",true);}
}
