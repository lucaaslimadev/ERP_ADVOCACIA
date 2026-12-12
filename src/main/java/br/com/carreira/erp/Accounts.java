package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Minha conta: troca de senha, avisos por e-mail, verificação em duas etapas e recuperação de senha. */
@RestController
class Accounts {
    static final int MAX_FAILURES = 5;
    static final int LOCK_MINUTES = 15;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Store store;
    private final PasswordEncoder passwords;
    private final Mail mail;

    Accounts(Store store, PasswordEncoder passwords, Mail mail) {
        this.store = store;
        this.passwords = passwords;
        this.mail = mail;
    }

    @GetMapping("/api/conta")
    Map<String, Object> me(Principal principal) {
        Account a = store.account(principal.getName());
        return store.row("""
            select name,email,role,notify_email,totp_enabled,last_login_at from accounts where id=?
            """, a.id());
    }

    record PasswordChange(String current, String password) {}

    @PutMapping("/api/conta/senha")
    @Transactional
    void changePassword(Principal principal, @RequestBody PasswordChange input) {
        Account a = store.account(principal.getName());
        checkPassword(a, input.current());
        store.write("update accounts set password_hash=?,session_version=session_version+1 where id=?",
            passwords.encode(password(input.password())), a.id());
        store.audit(a, "Senha alterada pelo próprio usuário", "Equipe", a.id());
    }

    record Notifications(boolean notifyEmail) {}

    @PutMapping("/api/conta/avisos")
    @Transactional
    void notifications(Principal principal, @RequestBody Notifications input) {
        Account a = store.account(principal.getName());
        store.write("update accounts set notify_email=? where id=?", input.notifyEmail(), a.id());
    }

    @PostMapping("/api/conta/2fa/inicio")
    @Transactional
    Map<String, String> startTwoFactor(Principal principal) {
        Account a = store.account(principal.getName());
        String secret = Totp.newSecret();
        store.write("update accounts set totp_pending=? where id=?", secret, a.id());
        Map<String, Object> office = store.row("select name from office_settings where id=1");
        String uri = Totp.uri(String.valueOf(office.get("name")), principal.getName(), secret);
        return Map.of("secret", secret.replaceAll("(.{4})", "$1 ").strip(), "qr", Totp.qrDataUrl(uri));
    }

    record Code(String code, String password) {}

    @PostMapping("/api/conta/2fa/ativar")
    @Transactional
    void enableTwoFactor(Principal principal, @RequestBody Code input) {
        Account a = store.account(principal.getName());
        // Com a sessão de outra pessoa aberta, dava para prender a conta num celular alheio (auditoria B10).
        checkPassword(a, input.password());
        String pending = (String) store.row("select totp_pending from accounts where id=? for update", a.id()).get("totp_pending");
        if (pending == null) throw bad("Gere o QR code novamente.");
        if (!Totp.verify(pending, input.code(), Instant.now())) throw bad("Código incorreto. Confira o horário do celular e tente de novo.");
        store.write("update accounts set totp_secret=totp_pending,totp_pending=null,totp_enabled=true where id=?", a.id());
        store.audit(a, "Verificação em duas etapas ativada", "Equipe", a.id());
    }

    @PostMapping("/api/conta/2fa/desativar")
    @Transactional
    void disableTwoFactor(Principal principal, @RequestBody Code input) {
        Account a = store.account(principal.getName());
        checkPassword(a, input.password());
        store.write("update accounts set totp_secret=null,totp_pending=null,totp_enabled=false where id=?", a.id());
        store.audit(a, "Verificação em duas etapas desativada", "Equipe", a.id());
    }

    /** Para quem perdeu o celular: a administração desliga a verificação e a pessoa configura de novo. */
    @PutMapping("/api/team/{id}/2fa-reset")
    @Transactional
    void resetTwoFactor(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        store.row("select id from accounts where id=?", id);
        store.write("""
            update accounts set totp_secret=null,totp_pending=null,totp_enabled=false,failed_logins=0,locked_until=null,
                session_version=session_version+1 where id=?
            """, id);
        store.audit(a, "Verificação em duas etapas redefinida pela administração", "Equipe", id);
    }

    @PutMapping("/api/team/{id}/desbloquear")
    @Transactional
    void unlock(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        store.write("update accounts set failed_logins=0,locked_until=null where id=?", id);
        store.audit(a, "Acesso desbloqueado", "Equipe", id);
    }

    // ---------- recuperação de senha ----------

    record Forgot(String email) {}

    /** Sempre responde igual, exista ou não a conta, para não revelar quais e-mails estão cadastrados. */
    @PostMapping("/api/public/senha/esqueci")
    @Transactional
    Map<String, String> forgot(@RequestBody Forgot input) {
        if (!mail.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "A recuperação por e-mail não está configurada. Fale com a administração do escritório.");
        }
        String email = optional(input.email(), 254).toLowerCase(java.util.Locale.ROOT);
        var account = store.rows("""
            select a.id,a.name,a.email from accounts a where a.email=? and a.enabled
              and not exists(select 1 from password_resets r where r.account_id=a.id and r.created_at > now() - interval '2 minutes')
            """, email);
        if (!account.isEmpty()) {
            long id = ((Number) account.get(0).get("id")).longValue();
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            store.write("update password_resets set used_at=now() where account_id=? and used_at is null", id);
            store.write("insert into password_resets(account_id,token_hash,expires_at) values(?,?,now() + interval '1 hour')",
                id, hash(token));
            mail.queue(email, "Redefinição de senha", """
                Olá, %s.

                Recebemos um pedido para redefinir sua senha de acesso. Para criar uma nova senha, abra o link abaixo
                (válido por 1 hora e por um único uso):

                %s

                Se não foi você, ignore este e-mail: sua senha atual continua valendo.
                """.formatted(account.get(0).get("name"), mail.link("/#redefinir=" + token)));
        }
        return Map.of("message", "Se o e-mail estiver cadastrado, enviaremos um link para criar uma nova senha.");
    }

    record Reset(String token, String password) {}

    @PostMapping("/api/public/senha/redefinir")
    @Transactional
    Map<String, String> reset(@RequestBody Reset input) {
        String token = required(input.token(), 200);
        var rows = store.rows("""
            select r.id,r.account_id,a.email,a.role from password_resets r join accounts a on a.id=r.account_id
            where r.token_hash=? and r.used_at is null and r.expires_at > now() and a.enabled for update of r
            """, hash(token));
        if (rows.isEmpty()) throw bad("Link inválido ou expirado. Peça um novo na tela de entrada.");
        var row = rows.get(0);
        store.write("update password_resets set used_at=now() where id=?", row.get("id"));
        store.write("""
            update accounts set password_hash=?,session_version=session_version+1,failed_logins=0,locked_until=null where id=?
            """, passwords.encode(password(input.password())), row.get("account_id"));
        store.write("insert into audit(account_id,action,entity,entity_id) values(?,?,?,?)",
            row.get("account_id"), "Senha redefinida por e-mail", "Equipe", row.get("account_id"));
        return Map.of("email", String.valueOf(row.get("email")), "role", String.valueOf(row.get("role")));
    }

    private void checkPassword(Account a, String current) {
        String hash = (String) store.row("select password_hash from accounts where id=?", a.id()).get("password_hash");
        if (current == null || !passwords.matches(current, hash)) throw bad("Senha atual incorreta.");
    }

    // ---------- login: bloqueio por tentativas e código de 6 dígitos ----------

    /** Detalhes do formulário de login: o código do autenticador, quando a conta usa verificação em duas etapas. */
    record LoginDetails(String code) {
        static LoginDetails from(HttpServletRequest request) {
            return new LoginDetails(request.getParameter("code"));
        }
    }

    /** Falta (ou está errado) o código do autenticador. */
    static class TwoFactorException extends AuthenticationException {
        TwoFactorException(String message) {
            super(message);
        }
    }

    @Component
    static class LoginGuard implements AuthenticationProvider {
        private final JdbcClient db;
        private final UserDetailsService users;
        private final DaoAuthenticationProvider passwordCheck;

        LoginGuard(JdbcClient db, UserDetailsService users, PasswordEncoder encoder) {
            this.db = db;
            this.users = users;
            this.passwordCheck = new DaoAuthenticationProvider(users);
            this.passwordCheck.setPasswordEncoder(encoder);
        }

        @Override
        public Authentication authenticate(Authentication authentication) {
            UserDetails user;
            try {
                user = users.loadUserByUsername(authentication.getName());
            } catch (UsernameNotFoundException e) {
                throw new BadCredentialsException("Confira o usuário e a senha.");
            }
            String email = user.getUsername();
            var state = db.sql("select locked_until > now() as locked, totp_enabled, totp_secret from accounts where email=?")
                .param(email).query().singleRow();
            if (Boolean.TRUE.equals(state.get("locked"))) {
                throw new LockedException("Acesso bloqueado por " + LOCK_MINUTES + " minutos após várias tentativas erradas. "
                    + "Aguarde ou peça o desbloqueio à administração.");
            }
            Authentication result;
            try {
                result = passwordCheck.authenticate(authentication);
            } catch (BadCredentialsException e) {
                fail(email);
                throw new BadCredentialsException("Confira o usuário e a senha.");
            } catch (DisabledException e) {
                throw new DisabledException("Acesso suspenso. Fale com a administração do escritório.");
            }
            if (Boolean.TRUE.equals(state.get("totp_enabled"))) {
                String code = authentication.getDetails() instanceof LoginDetails d ? d.code() : null;
                if (code == null || code.isBlank()) throw new TwoFactorException("Digite o código de 6 dígitos do aplicativo autenticador.");
                if (!Totp.verify((String) state.get("totp_secret"), code, Instant.now())) {
                    fail(email);
                    throw new TwoFactorException("Código incorreto. Use o código que aparece agora no aplicativo.");
                }
            }
            db.sql("update accounts set failed_logins=0,locked_until=null,last_login_at=now() where email=?").param(email).update();
            return result;
        }

        private void fail(String email) {
            db.sql("""
                update accounts set
                    locked_until = case when failed_logins + 1 >= ? then now() + make_interval(mins => ?) else locked_until end,
                    failed_logins = case when failed_logins + 1 >= ? then 0 else failed_logins + 1 end
                where email=?
                """).param(MAX_FAILURES).param(LOCK_MINUTES).param(MAX_FAILURES).param(email).update();
        }

        @Override
        public boolean supports(Class<?> type) {
            return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
        }
    }

    static Map<String, Object> failure(AuthenticationException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", e instanceof BadCredentialsException || e.getMessage() == null ? "Confira o usuário e a senha." : e.getMessage());
        body.put("twoFactor", e instanceof TwoFactorException);
        return body;
    }
}
