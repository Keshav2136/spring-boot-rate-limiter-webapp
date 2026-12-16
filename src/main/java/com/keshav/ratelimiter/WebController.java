package com.keshav.ratelimiter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Server-rendered web UI (Thymeleaf) over the same RateLimitService as the REST API. */
@Controller
public class WebController {
    private final RateLimitService service;
    public WebController(RateLimitService service) { this.service = service; }

    @GetMapping("/")
    public String home(@RequestParam(required = false) String statusKey, Model model) {
        model.addAttribute("trackedKeys", service.trackedKeys());
        if (statusKey != null && !statusKey.isBlank())
            model.addAttribute("decision", service.status(statusKey.trim()));
        return "index";
    }

    @PostMapping("/check")
    public String check(@RequestParam String key,
                        @RequestParam(required = false) Integer limit,
                        @RequestParam(required = false) Long windowSeconds,
                        RedirectAttributes flash) {
        try {
            RateLimitService.Decision d = service.check(key.trim(), limit, windowSeconds);
            flash.addFlashAttribute("decision", d);
            flash.addFlashAttribute(d.allowed() ? "message" : "error",
                    d.allowed() ? "Allowed. " + d.remaining() + " tokens remaining for " + d.key() + "."
                                : "Rate limited. Retry after " + d.retryAfterMillis() + " ms.");
        } catch (RuntimeException e) { flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/";
    }

    @PostMapping("/reset")
    public String reset(@RequestParam String key, RedirectAttributes flash) {
        boolean existed = service.reset(key.trim());
        flash.addFlashAttribute("message", existed ? "Bucket reset for " + key.trim() + "."
                                                   : "No bucket existed for " + key.trim() + ".");
        return "redirect:/";
    }
}
