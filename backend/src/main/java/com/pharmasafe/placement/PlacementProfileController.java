package com.pharmasafe.placement;

import com.pharmasafe.education.EducationService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/placement/profile")
public class PlacementProfileController {
 private final EducationService education;private final PlacementService placement;
 public PlacementProfileController(EducationService education,PlacementService placement){this.education=education;this.placement=placement;}
 @GetMapping public Map<String,Object> profile(Authentication auth){placement.role(placement.actor(auth.getName()),"ROLE_STUDENT");return education.myProfile(auth.getName());}
 @PutMapping public Map<String,Object> save(Authentication auth,@Valid @RequestBody EducationService.CareerProfileInput input){placement.role(placement.actor(auth.getName()),"ROLE_STUDENT");return education.saveCareerProfile(auth.getName(),input);}
}
