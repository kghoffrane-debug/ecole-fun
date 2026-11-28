package tn.ecole.fun.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import tn.ecole.fun.model.Grade;
import tn.ecole.fun.model.School;
import tn.ecole.fun.repo.GradeRepository;
import tn.ecole.fun.repo.StudentRepository;
import tn.ecole.fun.repo.SubjectRepository;
import tn.ecole.fun.service.CurrentUserService;
import tn.ecole.fun.service.GradeWriteService;

@Controller
@RequestMapping("/grades")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
public class GradeController {
    private final GradeRepository grades;
    private final StudentRepository students;
    private final SubjectRepository subjects;
    private final CurrentUserService cu;
    private final GradeWriteService gradeWrites;

    public GradeController(GradeRepository grades, StudentRepository students, SubjectRepository subjects,
                           CurrentUserService cu, GradeWriteService gradeWrites) {
        this.grades = grades;
        this.students = students;
        this.subjects = subjects;
        this.cu = cu;
        this.gradeWrites = gradeWrites;
    }

    @GetMapping
    public String list(Model m) {
        m.addAttribute("grades", grades.findBySchoolAndDeletedFalseOrderByIdDesc(cu.school()));
        return "grades/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('TEACHER')")
    public String create(@RequestParam(required = false) Long studentId, Model m) {
        Grade g = new Grade();
        if (studentId != null) {
            g.setStudent(students.findByIdAndSchoolAndDeletedFalse(studentId, cu.school()).orElseThrow(Http::notFound));
        }
        return form(m, g);
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('TEACHER')")
    public String edit(@PathVariable Long id, Model m) {
        return form(m, gradeWrites.findForEdit(id));
    }

    private String form(Model m, Grade g) {
        School school = cu.school();
        m.addAttribute("g", g);
        m.addAttribute("students", students.findBySchoolAndDeletedFalseOrderByLastNameAscFirstNameAsc(school));
        m.addAttribute("subjects", subjects.findBySchoolAndDeletedFalseOrderByNameAsc(school));
        return "grades/form";
    }

    @PostMapping("/save")
    @PreAuthorize("hasRole('TEACHER')")
    public String save(@RequestParam(required = false) Long id,
                       @RequestParam Long studentId,
                       @RequestParam Long subjectId,
                       @RequestParam String title,
                       @RequestParam double score,
                       @RequestParam(defaultValue = "1") int trimester,
                       RedirectAttributes ra) {
        if (score < 0 || score > 20) {
            ra.addFlashAttribute("err", "La note doit être comprise entre 0 et 20.");
            return id == null ? "redirect:/grades/new" : "redirect:/grades/" + id + "/edit";
        }
        gradeWrites.save(id, studentId, subjectId, title, score, trimester);
        ra.addFlashAttribute("ok", "Note enregistrée ! ⭐");
        return "redirect:/grades";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('TEACHER')")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        gradeWrites.delete(id);
        ra.addFlashAttribute("ok", "Note supprimée.");
        return "redirect:/grades";
    }
}
