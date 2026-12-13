package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import com.payflow.exception.RegistrationException;
import com.payflow.form.LoginForm;
import com.payflow.form.RegistrationForm;
import com.payflow.interceptor.CsrfInterceptor;
import com.payflow.security.CredentialAttemptLimiter;
import com.payflow.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

/**
 * Register, login, logout.
 *
 * Pattern used by every form in PayFlow:
 *   - invalid input  -> return the view name: the same form is shown again
 *                       with error messages and the user's input kept
 *   - success        -> "redirect:..." with a flash message (Post/Redirect/Get),
 *                       so refreshing the next page cannot submit the form twice
 */
@Controller
public class AuthController {

    private final UserService userService;
    private final CredentialAttemptLimiter credentialAttemptLimiter;

    public AuthController(UserService userService, CredentialAttemptLimiter credentialAttemptLimiter) {
        this.userService = userService;
        this.credentialAttemptLimiter = credentialAttemptLimiter;
    }

    // ---------- Register ----------

    @GetMapping("/register")
    public String showRegisterForm(Model model) {
        model.addAttribute("registrationForm", new RegistrationForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registrationForm") RegistrationForm form,
                           BindingResult bindingResult,
                           RedirectAttributes redirectAttributes) {
        // Checks that involve two fields are added by hand to the same BindingResult.
        if (!bindingResult.hasFieldErrors("password")
                && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "mismatch", "Passwords do not match");
        }
        if (!bindingResult.hasFieldErrors("pin") && !form.getPin().equals(form.getConfirmPin())) {
            bindingResult.rejectValue("confirmPin", "mismatch", "PINs do not match");
        }
        if (bindingResult.hasErrors()) {
            return "register";
        }

        try {
            Account account = userService.register(form);
            redirectAttributes.addFlashAttribute("success",
                    "Registration successful! Your VPA is " + account.getVpa() + ". Please log in.");
            return "redirect:/login";
        } catch (RegistrationException e) {
            bindingResult.rejectValue(e.getField(), "registration", e.getMessage());
            return "register";
        }
    }

    // ---------- Login ----------

    @GetMapping("/login")
    public String showLoginForm(Model model, HttpSession session) {
        if (session.getAttribute(SessionUser.SESSION_KEY) != null) {
            return "redirect:/dashboard"; // already logged in
        }
        model.addAttribute("loginForm", new LoginForm());
        return "login";
    }

    @PostMapping("/login")
    public String login(@Valid @ModelAttribute("loginForm") LoginForm form,
                        BindingResult bindingResult,
                        HttpServletRequest request,
                        RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "login";
        }

        Optional<SessionUser> user = credentialAttemptLimiter.verifyLogin(request.getRemoteAddr(),
                () -> userService.login(form.getUsername(), form.getPassword()));
        if (user.isEmpty()) {
            // Same message for "no such user" and "wrong password", so nobody can
            // use this page to find out which usernames exist.
            redirectAttributes.addFlashAttribute("error", "Invalid username or password");
            return "redirect:/login";
        }

        // Give the browser a NEW session id at login. This defeats "session
        // fixation": an attacker who planted a session id before login cannot
        // reuse it afterwards.
        request.getSession(true);
        request.changeSessionId();
        // The session keeps its attributes, so also replace the CSRF token
        // that was handed out before login.
        CsrfInterceptor.rotateToken(request.getSession());
        request.getSession().setAttribute(SessionUser.SESSION_KEY, user.get());
        return "redirect:/dashboard";
    }

    // ---------- Logout ----------

    /** A CSRF-protected POST invalidates the authenticated session. */
    @PostMapping("/logout")
    public String logout(HttpSession session, RedirectAttributes redirectAttributes) {
        session.invalidate(); // throws away the badge and everything else in the session
        redirectAttributes.addFlashAttribute("success", "You have been logged out.");
        return "redirect:/login";
    }
}
