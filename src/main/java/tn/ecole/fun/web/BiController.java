package tn.ecole.fun.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import tn.ecole.fun.bi.BiService;
import tn.ecole.fun.bi.RiskBiDto;

import java.util.List;

@Controller
@RequestMapping("/bi")
@PreAuthorize("hasRole('ADMIN')")
public class BiController {
    private final BiService biService;

    public BiController(BiService biService) {
        this.biService = biService;
    }

    @GetMapping
    public String dashboard() {
        return "bi/index";
    }

    @GetMapping("/general")
    public String general(Model model) {
        model.addAttribute("general", biService.general());
        model.addAttribute("finance", biService.financial());
        return "bi/general";
    }

    @GetMapping("/finance")
    public String finance(Model model) {
        model.addAttribute("general", biService.general());
        model.addAttribute("finance", biService.financial());
        return "bi/finance";
    }

    @GetMapping("/pedagogie")
    public String pedagogie(Model model) {
        model.addAttribute("pedagogie", biService.pedagogical());
        model.addAttribute("finance", biService.financial());
        return "bi/pedagogie";
    }

    @GetMapping("/risques")
    public String risques(Model model) {
        List<RiskBiDto.StudentRisk> students = biService.risks().students();
        model.addAttribute("risques", students);
        model.addAttribute("finance", biService.financial());
        model.addAttribute("studentRiskCount", students.size());
        model.addAttribute("highRiskCount",
                students.stream().filter(student -> "ÉLEVÉ".equals(student.level())).count());
        model.addAttribute("mediumRiskCount",
                students.stream().filter(student -> "MOYEN".equals(student.level())).count());
        model.addAttribute("lowRiskCount",
                students.stream().filter(student -> "FAIBLE".equals(student.level())).count());
        return "bi/risques";
    }

    @GetMapping("/strategie")
    public String strategie(Model model) {
        model.addAttribute("strategie", biService.strategy());
        return "bi/strategie";
    }
}
