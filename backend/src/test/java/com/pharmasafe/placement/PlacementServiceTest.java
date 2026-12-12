package com.pharmasafe.placement;
import com.pharmasafe.entity.User;
import com.pharmasafe.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PlacementServiceTest {
  private final JdbcTemplate db=mock(JdbcTemplate.class);
  private final UserRepository users=mock(UserRepository.class);
  private final PlacementService service=new PlacementService(db,users,mock(PasswordEncoder.class));
  private void account(String role){
    var user=new User("test","hash",role);user.setId(5L);when(users.findByUsername("test")).thenReturn(Optional.of(user));
  }
  @Test void clinicalUserCannotEnterPlacement(){
    account("ROLE_CASE_PROCESSOR");
    assertThrows(AccessDeniedException.class,()->service.overview("test"));verifyNoInteractions(db);
  }
  @Test void recruiterWithoutVerifiedScopeCannotReadOrPublish(){
    account("ROLE_RECRUITER");
    assertThrows(AccessDeniedException.class,()->service.overview("test"));
  }
  @Test void studentMustExplicitlyConsentBeforeApplying(){
    account("ROLE_STUDENT");
    when(db.queryForList(anyString(),eq(5L))).thenReturn(List.of(Map.of("id",11L,"college_id",12L)));
    assertThrows(IllegalArgumentException.class,()->service.apply("test",100L,new PlacementService.ApplyInput(false,true,"statement")));
  }
  @Test void studentCannotManageCompanies(){
    account("ROLE_STUDENT");
    when(db.queryForList(anyString(),eq(5L))).thenReturn(List.of(Map.of("id",11L,"college_id",12L)));
    assertThrows(AccessDeniedException.class,()->service.createCompany("test",new PlacementService.CompanyInput("Test","","")));
  }
}
