package com.zjguide.web.controller;

import com.zjguide.common.BusinessException;
import com.zjguide.common.SessionKeys;
import com.zjguide.service.AuthService;
import com.zjguide.service.CurrentUserService;
import com.zjguide.service.UserService;
import com.zjguide.service.dto.LoginCommand;
import com.zjguide.service.dto.LoginUser;
import com.zjguide.service.dto.RegisterCommand;
import com.zjguide.web.form.LoginForm;
import com.zjguide.web.form.RegisterForm;
import com.zjguide.web.support.ReturnUrlResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 认证相关页面：注册、登录、退出。
 *
 * <p>注册与登录均采用 Post/Redirect/Get，成功后重定向，避免刷新造成重复提交。</p>
 */
@Controller
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final UserService userService;
    private final AuthService authService;
    private final CurrentUserService currentUserService;

    public AuthController(UserService userService,
                          AuthService authService,
                          CurrentUserService currentUserService) {
        this.userService = userService;
        this.authService = authService;
        this.currentUserService = currentUserService;
    }

    // ---------------- 注册（U01） ----------------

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

    // ---------------- 登录（U02） ----------------

    @GetMapping("/login")
    public String loginPage(@RequestParam(value = "returnUrl", required = false) String returnUrl,
                            Model model) {
        // 已登录用户不必再看登录页
        if (currentUserService.getCurrentUser().isPresent()) {
            return "redirect:/";
        }

        model.addAttribute("pageTitle", "登录");
        if (!model.containsAttribute("form")) {
            LoginForm form = new LoginForm();
            form.setReturnUrl(ReturnUrlResolver.resolve(returnUrl));
            model.addAttribute("form", form);
        }
        return "login";
    }

    @PostMapping("/login")
    public String login(@Valid @ModelAttribute("form") LoginForm form,
                        BindingResult bindingResult,
                        Model model,
                        HttpServletRequest request,
                        RedirectAttributes redirectAttributes) {
        model.addAttribute("pageTitle", "登录");

        if (bindingResult.hasErrors()) {
            return "login";
        }

        LoginUser loginUser;
        try {
            loginUser = authService.authenticate(
                    new LoginCommand(form.getUsername(), form.getPassword()));
        } catch (BusinessException ex) {
            // 凭据无效与账号禁用共用同一文案，不泄露账号是否存在
            model.addAttribute("globalError", ex.getMessage());
            return "login";
        }

        HttpSession session = request.getSession(true);
        // 防会话固定攻击：登录成功后更换 Session id
        request.changeSessionId();
        session.setAttribute(SessionKeys.LOGIN_USER_ID, loginUser.id());

        log.info("用户登录成功：id={}, username={}", loginUser.id(), loginUser.username());

        redirectAttributes.addFlashAttribute("message", "欢迎回来，" + loginUser.nickname());
        return "redirect:" + ReturnUrlResolver.resolve(form.getReturnUrl());
    }

    // ---------------- 退出（U02） ----------------

    /**
     * 退出登录。
     *
     * <p>采用 POST 而非 GET：GET 退出可被第三方页面用 &lt;img&gt; 触发，属于 CSRF 风险。</p>
     */
    @PostMapping("/logout")
    public String logout(HttpServletRequest request, RedirectAttributes redirectAttributes) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        redirectAttributes.addFlashAttribute("message", "已退出登录");
        return "redirect:/";
    }
}
