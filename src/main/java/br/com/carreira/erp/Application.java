package br.com.carreira.erp;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;

@SpringBootApplication
@EnableScheduling
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService users(JdbcClient db, @Value("${ADMIN_LOGIN_ALIAS:}") String adminAlias,
                             @Value("${ADMIN_EMAIL:}") String adminEmail) {
        String alias = adminAlias.strip().toLowerCase(Locale.ROOT);
        String configuredAdmin = adminEmail.strip().toLowerCase(Locale.ROOT);
        return login -> {
            String identifier = login.strip().toLowerCase(Locale.ROOT);
            boolean aliasConfigured = !alias.isEmpty() && !configuredAdmin.isEmpty();
            boolean byAlias = aliasConfigured && identifier.equals(alias);
            if (aliasConfigured && !byAlias && identifier.equals(configuredAdmin)) {
                throw new UsernameNotFoundException("Conta não encontrada.");
            }
            return db.sql("""
                    select email, password_hash, role, enabled, session_version from accounts
                    where email = ? and (not ? or role='ADMIN')
                    """)
                .param(byAlias ? configuredAdmin : identifier).param(byAlias)
                .query((row, i) -> User.withUsername(row.getString("email"))
                    .password(row.getString("password_hash"))
                    .authorities("ROLE_" + row.getString("role"), versionAuthority(row.getLong("session_version")))
                    .disabled(!row.getBoolean("enabled")).build())
                .optional().orElseThrow(() -> new UsernameNotFoundException("Conta não encontrada."));
        };
    }

    @Bean
    SecurityFilterChain filter(HttpSecurity http, JdbcClient db, Accounts.LoginGuard guard,
                               com.fasterxml.jackson.databind.ObjectMapper json) throws Exception {
        // Só o LoginGuard confere o login (senha, bloqueio por tentativas e código de 6 dígitos), sem gerenciador "pai".
        return http.authenticationManager(new org.springframework.security.authentication.ProviderManager(guard))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/index.html", "/app.css", "/app.js", "/editorial", "/portal/**",
                    "/logo.png", "/mark.png", "/fonts/**", "/manifest.webmanifest", "/sw.js", "/login", "/api/session", "/api/activate", "/api/public/**", "/api/site/leads", "/api/health").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                                FilterChain chain) throws ServletException, IOException {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.isAuthenticated()) {
                        boolean valid = db.sql("select session_version from accounts where email=? and enabled")
                            .param(auth.getName()).query(Long.class).optional()
                            .map(version -> auth.getAuthorities().stream()
                                .anyMatch(item -> item.getAuthority().equals(versionAuthority(version))))
                            .orElse(false);
                        if (!valid) {
                            var session = request.getSession(false);
                            if (session != null) session.invalidate();
                            SecurityContextHolder.clearContext();
                        }
                    }
                    chain.doFilter(request, response);
                }

                @Override
                protected boolean shouldNotFilter(HttpServletRequest request) {
                    return !request.getServletPath().startsWith("/api/")
                        && !request.getServletPath().equals("/logout");
                }
            }, AnonymousAuthenticationFilter.class)
            .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                .ignoringRequestMatchers("/api/site/leads", "/api/public/webhooks/**"))
            .formLogin(form -> form.loginPage("/").loginProcessingUrl("/login")
                .authenticationDetailsSource(Accounts.LoginDetails::from)
                .successHandler((request, response, authentication) -> response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                .failureHandler((request, response, exception) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    json.writeValue(response.getOutputStream(), Accounts.failure(exception));
                }))
            .logout(logout -> logout.logoutSuccessHandler((request, response, authentication) ->
                response.setStatus(HttpServletResponse.SC_NO_CONTENT)))
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED)))
            .build();
    }

    private static String versionAuthority(long version) {
        return "SESSION_VERSION_" + version;
    }

    @Bean
    ApplicationRunner bootstrap(JdbcClient db, Environment env, PasswordEncoder passwords) {
        return args -> {
            String email = env.getProperty("ADMIN_EMAIL", "").strip().toLowerCase(Locale.ROOT);
            String password = env.getProperty("ADMIN_PASSWORD", "");
            if (db.sql("select count(*) from accounts where role = 'ADMIN' and enabled").query(Long.class).single() == 0) {
                if (email.isBlank() || password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                    throw new IllegalStateException("Configure ADMIN_EMAIL e ADMIN_PASSWORD (mínimo de 12 caracteres).");
                }
                db.sql("""
                    insert into accounts(name,email,password_hash,role) values ('Administração',?,?, 'ADMIN')
                    """).param(email).param(passwords.encode(password)).update();
            }
        };
    }
}
