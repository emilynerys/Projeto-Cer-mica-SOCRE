# Segurança do SOCRE

Levantamento de 09/11/2026: o que o sistema já tem, o que falta e o que precisa ser feito antes e depois de colocar na nuvem. A lista para marcar no dia da publicação está em [CONFERENCIA_NUVEM.md](CONFERENCIA_NUVEM.md).

## O que o sistema já tem

| Tema | Como funciona | Onde está | Testado em |
| --- | --- | --- | --- |
| Senhas | Guardadas só como resumo BCrypt (custo 12, com valor aleatório por usuário), nunca em texto. Mínimo de 8 caracteres. O Administrador não vê a senha de ninguém. | `SecurityConfig`, `CadastroService`, `SenhaController` | `SegurancaTest` |
| Senha provisória | Conta nova ou senha redefinida obriga a troca antes de usar qualquer tela. | `VerificarSessaoFilter` | `TelasEtapasTest`, `SegurancaTest` |
| Sem autocadastro | Só o Administrador cria contas (RNF09). | `AdminController` | `TelasEtapasTest` |
| Permissões no servidor | Cada endereço exige o perfil certo; digitar a URL de uma tela proibida leva a "Acesso negado". O Registro de Produção só vê a própria unidade e os próprios lançamentos. | `SecurityConfig`, `RegistroApoio` | `FluxoMarombaTest`, `SegurancaTest` |
| Formulário falso (CSRF) | Todo formulário leva um código secreto; sem ele, o envio é recusado. | Spring Security | `FluxoMarombaTest`, `SegurancaTest` |
| Código malicioso (XSS) | Texto digitado é mostrado como texto. O navegador só executa scripts e estilos do próprio sistema (Content-Security-Policy), e nenhum outro site pode embutir as páginas. | `SecurityConfig`, Thymeleaf | `SegurancaTest` |
| Sessão | Cookie `SOCRE_SESSION` com HttpOnly e SameSite=Lax (Secure quando há HTTPS). Sessões guardadas no banco. Registro de Produção: 3 dias sem uso; demais perfis: 15 dias após o login. Conta desativada, senha redefinida ou perfil alterado encerram a sessão na hora. | `SecurityConfig`, `PoliticaSessao`, `VerificarSessaoFilter` | `PoliticaSessaoTest`, `FluxoMarombaTest` |
| Login | Senha errada e conta inexistente recebem a mesma resposta, sem revelar quem existe. | Spring Security | `SegurancaTest` |
| Auditoria imutável | Toda criação, correção, validação, cancelamento, marco de fornada e redefinição de senha fica registrada. A conta de banco usada pelo sistema não consegue alterar nem apagar a auditoria; a conta das migrations é outra. A senha nunca vai para a trilha. | `auditoria`, migrations V1–V8 | `FluxoMarombaTest`, `SegurancaTest` |
| Integridade | Lançamento e auditoria gravados na mesma transação; envio repetido não duplica; edição simultânea não sobrescreve a outra. | `RegistroApoio`, serviços | `FluxoMarombaTest` |
| Erros | A tela de erro não mostra detalhes técnicos nem rastros do código. | `application.yml` | — |
| Segredos | Senhas do banco ficam em variáveis de ambiente; os arquivos locais com senhas (`.local/`) não entram no Git. | `.gitignore`, `scripts/` | — |

## O que falta (fazer depois)

### Antes de colocar na nuvem (urgente)
1. **Criar o primeiro Administrador fora do perfil `dev`.** Hoje a única forma de ter usuários é o perfil `dev`, que cria as contas de demonstração com senha conhecida. Sugestão: ler `SOCRE_ADMIN_LOGIN` e `SOCRE_ADMIN_SENHA` do ambiente e criar a conta só quando o banco não tem nenhum usuário, com troca de senha obrigatória no primeiro acesso.
2. **Nunca publicar com o perfil `dev`** nem com uma cópia do banco `socre_dev`.
3. **Configuração do servidor:** HTTPS, `SECURE_COOKIE=true`, `SERVER_ADDRESS=0.0.0.0`, `SERVER_FORWARDHEADERSSTRATEGY=framework` e senhas do banco só nas variáveis do provedor.
4. **Duas contas no banco da nuvem:** dona das tabelas (migrations) e de execução (sem poder alterar a auditoria), como nos scripts locais.
5. **Backup automático** do banco, com um teste de restauração.

### Logo depois
6. **Limite de tentativas de login:** bloquear a conta, ou o endereço, por alguns minutos depois de várias senhas erradas. Hoje dá para tentar sem parar.
7. **Senhas mais fortes:** hoje o mínimo é 8 caracteres. Pensar em exigir 10 ou 12, ou bloquear senhas muito comuns.
8. **Acesso do Administrador aos indicadores:** a RN05 diz que ele vê tudo, mas o painel está liberado só para os dois Gestores. Decidir e ajustar o código ou a regra.
9. **Registro de acessos:** guardar os logins feitos e os que falharam, para conferir tentativas suspeitas. Hoje só as ações ficam na auditoria.
10. **Atualizar as dependências** (Spring Boot, driver do PostgreSQL, Chart.js) de tempos em tempos, por causa das correções de segurança.

### Para o TCC (opcional)
- Citar estes itens na metodologia e nos resultados como requisitos de segurança (RNF08, RNF09, RNF10) e como trabalhos futuros (itens 6 a 10).
