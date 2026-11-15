# Resultados dos testes do sistema (15/11/2026)

## 1. Testes automatizados

Executados com `scripts/testar.ps1` (JUnit, MockMvc e PostgreSQL real no banco separado `socre_test`). **46 testes, 46 aprovados, nenhuma falha.**

| Grupo (classe) | Testes | O que verifica |
| --- | --- | --- |
| Maromba e acesso (`FluxoMarombaTest`) | 16 | Login, perfis, quem lança, corrige e valida; envio repetido sem duplicar, inclusive simultâneo; controle de versão; valores inválidos; auditoria imutável no banco; rollback quando a auditoria falha |
| Fornadas (`FluxoFornadaTest`) | 8 | Abertura pelo Gestor e numeração no mês; até duas em andamento; avisos e limite de 45 linhas; balanço e conclusão com diferença; correção e cancelamento com motivo; validação em lote; inventário inicial; horários da queima e velocidade |
| Telas (`TelasEtapasTest`) | 13 | Enforna e Desenforna pela tela; validação por dia; inventário; fornadas e horários; Status do Forno e conferência com as fornadas; PDF; CSV; importação; cadastros do Administrador (inclui troca de senha obrigatória no primeiro acesso); filtros do painel; Gestor lançando já validado e estoque |
| Segurança (`SegurancaTest`) | 6 | Atividade recente só para o Administrador; texto digitado exibido como texto (sem execução de script); senha só como resumo BCrypt e nunca na trilha; cabeçalhos de segurança e cookie protegido; login sem revelar se a conta existe e com token anti-falsificação; senha redefinida obriga troca |
| Política de sessão (`PoliticaSessaoTest`) | 3 | 3 dias sem uso para o Registro de Produção; 15 dias após o login para os demais; sessão sem data de autenticação recusada |

### Lista completa, por grupo

**Maromba e acesso (16)**
1. Cada formato com produção vira um registro; o formato zerado não gera registro.
2. Fluxo completo: o valor original fica guardado depois da correção, e os indicadores só contam lançamentos validados.
3. Reenviar o mesmo formulário (a mesma chave de envio), mesmo ao mesmo tempo, não duplica o lançamento.
4. Reaproveitar a chave de envio com outros valores não altera o registro já gravado.
5. Dois envios diferentes no mesmo instante não criam duas Marombas do mesmo dia e formato.
6. O Registro de Produção não vê nem edita o lançamento de outra pessoa, mesmo na mesma unidade.
7. O Gestor Geral só consulta, e o Administrador não cria lançamentos.
8. Uma versão antiga da tela não sobrescreve uma alteração mais nova, e o lançamento validado fica bloqueado para o Registro.
9. Valores inválidos não são gravados e não geram auditoria.
10. O banco impede alterar ou apagar a auditoria com a conta usada pelo sistema.
11. Se a auditoria falhar, o lançamento inteiro é desfeito.
12. O login aceita a senha correta e recusa a incorreta.
13. Os endereços exigem login, perfil certo e o código anti-falsificação.
14. As telas abrem com os dados e as permissões de cada perfil.
15. O envio pelo rascunho (JSON) preserva o reenvio seguro e recusa números quebrados.
16. Conta desativada e sessão expirada encerram a sessão que estava aberta.

**Fornadas (8)**
1. O Gestor abre a fornada, numerada no mês, com no máximo duas em andamento.
2. Os avisos pedem confirmação, e a Enforna acima da capacidade do forno é bloqueada.
3. Desenforna com balanço da fornada e conclusão mostrando a diferença.
4. Correção exige motivo, e o Gestor corrige um lançamento validado, que continua validado.
5. Cancelamento exige motivo e libera a mesma data para um novo lançamento.
6. A validação em lote só mexe nos lançamentos pendentes.
7. O inventário inicial é informado uma única vez, e lançamentos anteriores à data dele são recusados.
8. Horários da queima e cálculo da velocidade em linhas por 24 horas.

**Telas (13)**
1. Enforna pela tela vai para a fornada que o Gestor abriu.
2. Desenforna pela tela, lista agrupada por dia e validação em lote.
3. Inventário inicial pela tela, uma única vez.
4. A tela de Fornadas mostra o balanço, e o Gestor marca os horários.
5. Status do Forno lançado pelo Gestor, com resumo, e consultado por todos os perfis.
6. O Status do Forno é conferido com as fornadas em andamento.
7. Os indicadores são exportados em PDF com os mesmos filtros da tela.
8. O Administrador cadastra usuário, a pessoa troca a senha no primeiro acesso, e o Administrador redefine a senha e desativa a conta.
9. O Administrador altera formato, capacidade do forno e motivos.
10. Os indicadores filtram por etapa e formato e mostram o movimento do pátio e a ocupação do forno.
11. A importação da carga histórica é conferida antes, entra validada e só pode ser feita uma vez.
12. Os lançamentos são exportados em CSV com os mesmos filtros, respeitando o acesso de cada perfil.
13. O Gestor lança já validado, corrige pela tela da fornada, e o estoque é calculado.

**Segurança (6)**
1. A atividade recente só abre para o Administrador e mostra quem fez o quê.
2. Texto digitado com código aparece como texto na tela, sem ser executado.
3. A senha é guardada só como resumo criptográfico (BCrypt) e nunca aparece na trilha de auditoria.
4. As respostas levam os cabeçalhos de segurança, e o cookie da sessão é protegido.
5. O login não revela se a conta existe e exige o código anti-falsificação.
6. A senha redefinida pelo Administrador obriga a troca no próximo acesso.

**Política de sessão (3)**
1. O Registro de Produção continua conectado enquanto usar o sistema ao menos a cada 3 dias, sem limite total.
2. Os demais perfis expiram exatamente 15 dias após o login, mesmo usando o sistema.
3. Sessão sem a data de autenticação não é aceita.

## 2. Tempo de resposta do servidor (RNF06: até 1 segundo)

**Método:** o sistema foi executado em uma cópia da versão portátil, com banco novo e separado dos dados de teste de uso, e acessado no próprio computador (sem rede externa). Para cada operação, foram feitas 2 ou 3 execuções de aquecimento, descartadas, e 20 medições. O tempo é o intervalo entre o envio da requisição e o recebimento completo da resposta, com o usuário Gestor de Produção autenticado.

**Ambiente:** notebook com Intel Core i7-13620H, 16 GB de memória, Windows 11, Java 21 e PostgreSQL 18. Base com poucos registros (40 lançamentos criados durante a própria medição).

| Operação | Medições | Média (ms) | Mediana (ms) | 95% abaixo de (ms) | Maior (ms) | Até 1 s? |
| --- | --- | --- | --- | --- | --- | --- |
| Gravar Maromba (2 formatos) | 20 | 37 | 34 | 52 | 86 | sim |
| Gravar Enforna | 20 | 35 | 37 | 47 | 49 | sim |
| Tela de lançamentos | 20 | 27 | 31 | 40 | 44 | sim |
| Lista de lançamentos | 20 | 29 | 28 | 40 | 45 | sim |
| Fornadas | 20 | 35 | 36 | 48 | 59 | sim |
| Status do Forno | 20 | 22 | 24 | 34 | 35 | sim |
| Estoque | 20 | 24 | 29 | 34 | 35 | sim |
| Painel de indicadores | 20 | 40 | 45 | 60 | 65 | sim |
| PDF dos indicadores | 20 | 25 | 25 | 34 | 44 | sim |
| CSV dos lançamentos | 20 | 20 | 25 | 35 | 40 | sim |

**Leitura:** o maior tempo observado foi 86 ms, cerca de 12 vezes abaixo do limite de 1 segundo. **Limitações:** a base tinha poucos registros, e a medição foi feita no computador de desenvolvimento. Vale repetir na nuvem, com a carga histórica importada.

## 3. O que ainda depende de uso real

- **Tempo de registro (RNF15, até 90 s):** cronometrar 5 a 10 lançamentos de cada etapa, feitos por uma pessoa, do acesso à tela até a confirmação.
- **Taxa de correção (RNF16, até 10%):** apurada na trilha de auditoria depois de alguns dias de uso na nuvem.
