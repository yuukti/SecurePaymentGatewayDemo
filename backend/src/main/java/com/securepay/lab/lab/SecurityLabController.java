package com.securepay.lab.lab;

import com.securepay.lab.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/lab")
@Tag(name = "Security Attack & Defense Lab", description = "Interactive attack simulations, secure validations, comparisons, and exportable security test reports")
public class SecurityLabController {

    private final SecurityLabService labService;

    public SecurityLabController(SecurityLabService labService) {
        this.labService = labService;
    }

    @GetMapping("/scenarios")
    @Operation(summary = "List all 8 security attack/defense lab scenarios")
    public Map<String, Object> scenarios() {
        return labService.getScenariosCatalog();
    }

    @PostMapping("/execute")
    @Operation(summary = "Execute a lab scenario in ATTACK_SIMULATION or SECURE_VALIDATION mode")
    public LabTestExecution execute(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @RequestBody SecurityLabService.ExecuteLabRequest req,
                                    HttpServletRequest httpReq) {
        return labService.executeScenario(principal, req, httpReq.getRemoteAddr());
    }

    @GetMapping("/executions")
    @Operation(summary = "List historical lab test executions")
    public Page<LabTestExecution> executions(@AuthenticationPrincipal AuthenticatedUser principal,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "25") int size) {
        return labService.listExecutions(principal, PageRequest.of(page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/report")
    @Operation(summary = "Export JSON test report of security lab executions")
    public Map<String, Object> report() {
        return labService.exportReport();
    }
}
