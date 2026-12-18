package com.zjguide.web.controller;

import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AppUser;
import com.zjguide.service.CurrentUserService;
import com.zjguide.service.UserService;
import com.zjguide.web.form.PasswordChangeForm;
import com.zjguide.web.form.ProfileForm;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 个人资料页面（U06 / FR-US-05）。
 *
 * <p>/my/** 由 LoginInterceptor 保护；资料修改使用 Post/Redirect/Get，
 * 业务校验集中在 UserService，控制器只负责表单装配与提示。</p>
 */
@Controller
@RequestMapping("/my/profile")
public class ProfileController {

    private static final Logger log = LoggerFactory.getLogger(ProfileController.class);

    private final UserService userService;
    private final CurrentUserService currentUserService;

    public ProfileController(UserService userService, CurrentUserService currentUserService) {
        this.userService = userService;
        this.currentUserService = currentUserService;
    }

    /** 资料页：展示当前用户信息。 */
    @GetMapping
    public String page(@RequestParam(value = "updated", required = false) String updated, Model model) {
        Long userId = currentUserService.requireLogin().id();
        AppUser user = userService.findById(userId).orElse(null);
        fillBaseModel(model, user);
        if (!model.containsAttribute("nicknameForm")) {
            ProfileForm form = new ProfileForm();
            form.setNickname(user == null ? null : user.getNickname());
            model.addAttribute("nicknameForm", form);
        }
        if (!model.containsAttribute("passwordForm")) {
            model.addAttribute("passwordForm", new PasswordChangeForm());
        }
        if ("nickname".equals(updated)) {
            model.addAttribute("successMessage", "昵称已更新");
        } else if ("password".equals(updated)) {
            model.addAttribute("successMessage", "密码已更新");
        }
        return "my/profile";
    }

    /** 修改昵称。 */
    @PostMapping("/nickname")
    public String updateNickname(@Valid @ModelAttribute("nicknameForm") ProfileForm form,
                                 BindingResult bindingResult, Model model,
                                 RedirectAttributes redirectAttributes) {
        Long userId = currentUserService.requireLogin().id();
        if (bindingResult.hasErrors()) {
            return renderWithErrors(userId, form, null, model);
        }
        try {
            userService.updateNickname(userId, form.getNickname());
        } catch (BusinessException ex) {
            model.addAttribute("globalError", ex.getMessage());
            return renderWithErrors(userId, form, null, model);
        }
        log.info("用户修改昵称：userId={}", userId);
        redirectAttributes.addFlashAttribute("message", "昵称已更新");
        return "redirect:/my/profile?updated=nickname";
    }

    /** 修改密码。 */
    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") PasswordChangeForm form,
                                 BindingResult bindingResult, Model model,
                                 RedirectAttributes redirectAttributes) {
        Long userId = currentUserService.requireLogin().id();
        if (!bindingResult.hasFieldErrors("newPassword")
                && !bindingResult.hasFieldErrors("confirmPassword")
                && !form.getNewPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "mismatch", "两次输入的新密码不一致");
        }
        if (bindingResult.hasErrors()) {
            return renderWithErrors(userId, null, form, model);
        }
        try {
            userService.changePassword(userId, form.getOldPassword(), form.getNewPassword());
        } catch (BusinessException ex) {
            model.addAttribute("globalError", ex.getMessage());
            return renderWithErrors(userId, null, form, model);
        }
        log.info("用户修改密码：userId={}", userId);
        redirectAttributes.addFlashAttribute("message", "密码已更新");
        return "redirect:/my/profile?updated=password";
    }

    /** 校验失败回显页面，保留已填写内容。 */
    private String renderWithErrors(Long userId, ProfileForm nicknameForm,
                                    PasswordChangeForm passwordForm, Model model) {
        AppUser user = userService.findById(userId).orElse(null);
        fillBaseModel(model, user);
        if (!model.containsAttribute("nicknameForm")) {
            ProfileForm fallback = new ProfileForm();
            fallback.setNickname(user == null ? null : user.getNickname());
            model.addAttribute("nicknameForm", nicknameForm != null ? nicknameForm : fallback);
        }
        if (!model.containsAttribute("passwordForm")) {
            model.addAttribute("passwordForm", passwordForm != null ? passwordForm : new PasswordChangeForm());
        }
        return "my/profile";
    }

    private void fillBaseModel(Model model, AppUser user) {
        model.addAttribute("pageTitle", "个人资料");
        model.addAttribute("profile", user);
    }
}
