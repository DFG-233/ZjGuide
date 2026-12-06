package com.zjguide.web.controller;

import com.zjguide.common.BusinessException;
import com.zjguide.service.UserService;
import com.zjguide.service.dto.RegisterCommand;
import com.zjguide.web.form.RegisterForm;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 注册页面与提交处理。
 *
 * <p>采用 Post/Redirect/Get：成功后重定向到登录页，避免刷新造成重复提交。</p>
 */
@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("pageTitle", "注册");
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new RegisterForm());
        }
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form,
                           BindingResult bindingResult,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        model.addAttribute("pageTitle", "注册");

        // 两次密码一致性属于跨字段校验，注解无法表达
        if (!bindingResult.hasFieldErrors("password")
                && !bindingResult.hasFieldErrors("confirmPassword")
                && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "mismatch", "两次输入的密码不一致");
        }

        if (bindingResult.hasErrors()) {
            return "register";
        }

        try {
            userService.register(new RegisterCommand(
                    form.getUsername(), form.getPassword(), form.getNickname()));
        } catch (BusinessException ex) {
            model.addAttribute("globalError", ex.getMessage());
            return "register";
        }

        redirectAttributes.addFlashAttribute("message", "注册成功，请登录");
        return "redirect:/login";
    }
}
