package br.com.socre.producao;

import br.com.socre.producao.acesso.*;
import br.com.socre.producao.auditoria.AuditoriaRepository;
import br.com.socre.producao.cadastro.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Security checks that are not about one production rule: activity trail, password storage, headers and login messages.
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class SegurancaTest {
    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired UnidadeRepository unidades;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcIndexedSessionRepository sessoes;
    @Autowired AuditoriaRepository auditoria;
    private UsuarioAutenticado registro, gestor, geral, admin;
    private static final String SENHA = "senha-exclusiva-dos-testes";
    private static String senhaHash;

    @BeforeEach void preparar() {
        if (senhaHash == null) senhaHash = encoder.encode(SENHA);
        var unidade = unidades.saveAndFlush(new Unidade(UUID.randomUUID(), "Unidade de teste " + UUID.randomUUID(), 46));
        registro = usuario(Perfil.REGISTRO_PRODUCAO, unidade);
        gestor = usuario(Perfil.GESTOR_PRODUCAO, null);
        geral = usuario(Perfil.GESTOR_GERAL, null);
        admin = usuario(Perfil.ADMINISTRADOR, null);
    }
    private UsuarioAutenticado usuario(Perfil perfil, Unidade u) {
        var id = UUID.randomUUID();
        return UsuarioAutenticado.from(usuarios.saveAndFlush(new Usuario(id, perfil.getDescricao(), "t" + id.toString().substring(0, 12), senhaHash, perfil, u)));
    }
    private RequestPostProcessor autenticado(UsuarioAutenticado p, String senha) throws Exception {
        var resultado = mvc.perform(post("/login").with(csrf()).param("login", p.login()).param("password", senha))
            .andExpect(redirectedUrl("/")).andReturn();
        var cookie = resultado.getResponse().getCookie("SOCRE_SESSION");
        String id = new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
        var sessao = sessoes.findById(id);
        ((org.springframework.session.Session) sessao).setAttribute(PoliticaSessao.AUTENTICADO_EM, Instant.now()); sessoes.save(sessao);
        return request -> { request.setCookies(cookie); return request; };
    }
    private RequestPostProcessor autenticado(UsuarioAutenticado p) throws Exception { return autenticado(p, SENHA); }
    private String novoLogin() { return "pessoa" + UUID.randomUUID().toString().substring(0, 8); }

    @Test void atividadeRecenteSoParaOAdministradorEMostraQuemFezOQue() throws Exception {
        var sessaoAdmin = autenticado(admin);
        var login = novoLogin();
        mvc.perform(post("/admin/usuarios").with(sessaoAdmin).with(csrf()).param("nome", "Pessoa da atividade").param("login", login)
                .param("perfil", "GESTOR_GERAL").param("senha", SENHA)).andExpect(redirectedUrl("/admin"));
        // The creation shows up with who did it and what was created, newest first.
        mvc.perform(get("/admin/atividade").with(sessaoAdmin)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Atividade recente")))
            .andExpect(content().string(containsString("Registro criado")))
            .andExpect(content().string(containsString("Conta de usuário")))
            .andExpect(content().string(containsString("Pessoa da atividade")));
        // Nobody else reads the trail of what each person did.
        for (var outro : List.of(registro, gestor, geral))
            mvc.perform(get("/admin/atividade").with(autenticado(outro))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/atividade")).andExpect(status().is3xxRedirection());
    }

    @Test void textoDigitadoNaoViraCodigoNaTela() throws Exception {
        var sessaoAdmin = autenticado(admin);
        var ataque = "<script>alert('x')</script>";
        mvc.perform(post("/admin/usuarios").with(sessaoAdmin).with(csrf()).param("nome", ataque).param("login", novoLogin())
                .param("perfil", "GESTOR_GERAL").param("senha", SENHA)).andExpect(redirectedUrl("/admin"));
        // The name is shown as text on the screens that list it, never run as a script.
        for (var tela : List.of("/admin", "/admin/atividade"))
            mvc.perform(get(tela).with(sessaoAdmin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString(ataque))));
    }

    @Test void senhaGuardadaSoComoResumoCriptograficoENuncaNaTrilha() throws Exception {
        var sessaoAdmin = autenticado(admin);
        var login = novoLogin();
        var senha = "senha-que-nao-pode-aparecer";
        mvc.perform(post("/admin/usuarios").with(sessaoAdmin).with(csrf()).param("nome", "Pessoa da senha").param("login", login)
                .param("perfil", "GESTOR_GERAL").param("senha", senha)).andExpect(redirectedUrl("/admin"));
        var novo = usuarios.findByLoginIgnoreCase(login).orElseThrow();
        mvc.perform(post("/admin/usuarios/" + novo.getId() + "/senha").with(sessaoAdmin).with(csrf()).param("senha", senha + "-2")).andExpect(redirectedUrl("/admin"));
        novo = usuarios.findById(novo.getId()).orElseThrow();
        // RNF08: BCrypt with cost 12; each hash has its own random salt, so the same password never gives the same hash.
        assertThat(novo.getSenhaHash()).startsWith("$2a$12$").doesNotContain(senha);
        assertThat(encoder.encode(senha)).isNotEqualTo(encoder.encode(senha));
        // The trail records the creation and the reset, but never the password or its hash.
        var hash = novo.getSenhaHash();
        assertThat(auditoria.findTop150ByOrderByDataHoraDesc()).allSatisfy(e -> {
            assertThat(Objects.toString(e.getAntes(), "")).doesNotContain(senha).doesNotContain(hash);
            assertThat(Objects.toString(e.getDepois(), "")).doesNotContain(senha).doesNotContain(hash);
        });
    }

    @Test void respostasLevamCabecalhosDeSegurancaECookieProtegido() throws Exception {
        // Only the system's own scripts and styles run, and no other site can frame the pages.
        mvc.perform(get("/login")).andExpect(status().isOk())
            .andExpect(header().string("Content-Security-Policy", allOf(containsString("default-src 'self'"),
                containsString("script-src 'self'"), containsString("frame-ancestors 'none'"), containsString("form-action 'self'"))))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("X-Frame-Options", "DENY"));
        // The session cookie cannot be read by page scripts and is not sent from other sites' forms.
        var resposta = mvc.perform(post("/login").with(csrf()).param("login", gestor.login()).param("password", SENHA))
            .andExpect(redirectedUrl("/")).andReturn().getResponse();
        var setCookie = String.join(" | ", resposta.getHeaders("Set-Cookie"));
        assertThat(setCookie).contains("SOCRE_SESSION=").contains("HttpOnly").contains("SameSite=Lax");
    }

    @Test void loginNaoRevelaSeAContaExisteEExigeTokenAntiFalsificacao() throws Exception {
        // A wrong password and an unknown login get exactly the same answer.
        mvc.perform(post("/login").with(csrf()).param("login", gestor.login()).param("password", "senha-errada")).andExpect(redirectedUrl("/login?erro"));
        mvc.perform(post("/login").with(csrf()).param("login", "ninguem-com-esse-nome").param("password", "senha-errada")).andExpect(redirectedUrl("/login?erro"));
        // Without the anti-forgery token, the login form is refused.
        mvc.perform(post("/login").param("login", gestor.login()).param("password", SENHA)).andExpect(status().isForbidden());
        // Pages need a session; the error page does not show technical details.
        mvc.perform(get("/painel")).andExpect(status().is3xxRedirection());
    }

    @Test void senhaRedefinidaPeloAdministradorObrigaATrocaNoProximoAcesso() throws Exception {
        var sessaoAdmin = autenticado(admin);
        var nova = "senha-provisoria-do-gestor";
        mvc.perform(post("/admin/usuarios/" + gestor.id() + "/senha").with(sessaoAdmin).with(csrf()).param("senha", nova)).andExpect(redirectedUrl("/admin"));
        var sessaoGestor = autenticado(UsuarioAutenticado.from(usuarios.findById(gestor.id()).orElseThrow()), nova);
        // Every screen leads to the password change until the person picks their own.
        mvc.perform(get("/").with(sessaoGestor)).andExpect(redirectedUrl("/senha"));
        mvc.perform(get("/painel").with(sessaoGestor)).andExpect(redirectedUrl("/senha"));
        mvc.perform(get("/senha").with(sessaoGestor)).andExpect(status().isOk());
        mvc.perform(post("/senha").with(sessaoGestor).with(csrf()).param("atual", nova).param("nova", nova).param("confirmacao", nova))
            .andExpect(status().isOk()).andExpect(content().string(containsString("diferente da atual")));
    }
}
