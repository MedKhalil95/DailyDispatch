package com.dailydispatch.dispatch.web;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.auth.UserDirectory;
import com.dailydispatch.dispatch.service.TaskService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** HTML pages. Role checks live in SecurityConfig; this only picks the page. */
@Controller
public class PageController {

    private final UserDirectory directory;
    private final TaskService tasks;
    private final ObjectMapper mapper;

    public PageController(UserDirectory directory, TaskService tasks, ObjectMapper mapper) {
        this.directory = directory;
        this.tasks = tasks;
        this.mapper = mapper;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal AppUser user) {
        if (user == null) return "redirect:/login";
        if (user.isManager()) return "redirect:/manager";
        if (user.isDelegation()) return "redirect:/delegation";
        return "redirect:/employee";
    }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal AppUser user, @RequestParam(required = false) String error, Model model) {
        if (user != null) return "redirect:/";
        model.addAttribute("error", switch (error == null ? "" : error) {
            case "" -> null;
            case "locked" -> "Too many attempts. Please wait a minute and try again.";
            case "unavailable" -> "Sign-in is temporarily unavailable. Please try again shortly.";
            default -> "Incorrect username or password.";
        });
        return "login";
    }

    @GetMapping("/manager")
    public String manager(@AuthenticationPrincipal AppUser user, Model model) {
        populate(user, model);
        model.addAttribute("employees", directory.employeeDirectory());
        return "manager";
    }

    @GetMapping("/employee")
    public String employee(@AuthenticationPrincipal AppUser user, Model model) {
        populate(user, model);
        return "employee";
    }

    @GetMapping("/delegation")
    public String delegation(@AuthenticationPrincipal AppUser user, Model model) {
        populate(user, model);
        return "delegation";
    }

    private void populate(AppUser user, Model model) {
        // window.APP_USER on the client — same keys the old templates emitted.
        Map<String, String> appUser = new LinkedHashMap<>();
        appUser.put("username", user.getUsername());
        appUser.put("role", user.getRole());
        appUser.put("display_name", user.getDisplayName());
        model.addAttribute("user", user);
        model.addAttribute("appUserJson", scriptSafeJson(appUser));
        model.addAttribute("today", tasks.today().toString());
    }

    /** JSON for the inline {@code window.APP_USER = ...;} script in the JSP pages. */
    private String scriptSafeJson(Map<String, String> value) {
        try {
            return JsonForScript.escape(mapper.writeValueAsString(value));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise the signed-in user", e);
        }
    }
}
