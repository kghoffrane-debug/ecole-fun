package tn.ecole.fun.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.ecole.fun.config.DataLoader;
import tn.ecole.fun.model.AppUser;
import tn.ecole.fun.model.Role;
import tn.ecole.fun.model.School;
import tn.ecole.fun.repo.AppUserRepository;
import tn.ecole.fun.repo.SchoolRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:school-controller;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "app.seed-demo=true",
        "app.superadmin-password=test-superadmin-password"
})
@AutoConfigureMockMvc
@Transactional
class SchoolControllerTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private SchoolRepository schools;
    @Autowired private AppUserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void superAdminCreatesSchoolAndDirectorTogether() throws Exception {
        mockMvc.perform(post("/schools/save")
                        .with(user("superadmin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "École test avec directeur")
                        .param("status", School.TRIAL)
                        .param("plan", "basic")
                        .param("directorName", "Directeur Test")
                        .param("directorUsername", "ecole-test-directeur")
                        .param("directorPassword", "TemporaryPass8"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/schools"));

        School school = schools.findFirstByName("École test avec directeur").orElseThrow();
        AppUser director = users.findByUsernameAndDeletedFalse("ecole-test-directeur").orElseThrow();
        assertThat(director.getRole()).isEqualTo(Role.ADMIN);
        assertThat(director.getSchool().getId()).isEqualTo(school.getId());
        assertThat(passwordEncoder.matches("TemporaryPass8", director.getPassword())).isTrue();

        String schoolList = mockMvc.perform(get("/schools").with(user("superadmin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(schoolList).contains("ecole-test-directeur");
    }

    @Test
    void duplicateDirectorUsernameDoesNotCreateSchoolOrChangeExistingAccount() throws Exception {
        AppUser existingDirector = users.findByUsernameAndDeletedFalse("palmiers-prof").orElseThrow();

        MvcResult result = mockMvc.perform(post("/schools/save")
                        .with(user("superadmin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "École à ne pas créer")
                        .param("status", School.TRIAL)
                        .param("plan", "basic")
                        .param("directorName", "Directeur en doublon")
                        .param("directorUsername", existingDirector.getUsername())
                        .param("directorPassword", "TemporaryPass8"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/schools/new"))
                .andReturn();

        assertThat(result.getFlashMap().get("err").toString()).contains("existe déjà");
        assertThat(schools.findByDeletedFalseOrderByNameAsc())
                .noneMatch(school -> "École à ne pas créer".equals(school.getName()));
        AppUser unchanged = users.findByUsernameAndDeletedFalse(existingDirector.getUsername()).orElseThrow();
        assertThat(unchanged.getId()).isEqualTo(existingDirector.getId());
        assertThat(unchanged.getFullName()).isEqualTo(existingDirector.getFullName());
    }
}
