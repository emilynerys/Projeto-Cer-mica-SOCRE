# Conferência para colocar o sistema na nuvem

## Antes de publicar

- [ ] **Não usar o perfil `dev` na nuvem.** Ele cria as contas de demonstração (`registro`, `gestor`, `geral`, `admin`) com uma senha conhecida. Na nuvem, a aplicação roda sem perfil.
- [ ] **Banco novo, não uma cópia do `socre_dev`.** O banco local tem as contas de demonstração e os dados dos testes de uso.
- [ ] **Primeiro Administrador:** fora do perfil `dev`, o banco começa sem nenhum usuário. É preciso criar a primeira conta de Administrador; ver "Pontos que ainda precisam de ajuste".
- [ ] **HTTPS ligado** no provedor, com `SECURE_COOKIE=true` (já é o padrão).
- [ ] **Variáveis de ambiente** no painel do provedor, nunca em arquivo do Git: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`, `DB_MIGRATION_PASSWORD`, `PORT`.
- [ ] **`SERVER_ADDRESS=0.0.0.0`**. O padrão `127.0.0.1` só aceita acesso do próprio servidor, e ninguém consegue abrir o sistema.
- [ ] **`SERVER_FORWARDHEADERSSTRATEGY=framework`** (assim mesmo, sem sublinhado entre as palavras), para o sistema saber que o acesso chegou por HTTPS quando o provedor usa proxy.
- [ ] **Duas contas no banco:** uma dona das tabelas (só para as migrations) e uma de execução, sem permissão de alterar a auditoria. Os scripts locais já fazem assim; na nuvem é preciso criar as duas.
- [ ] **Backup automático do banco** ligado no provedor, e um teste de restauração.
- [ ] Rodar `scripts/testar.ps1` na versão que vai ser publicada (46 testes aprovados).

## Logo depois de publicar

- [ ] Entrar como Administrador, trocar a senha provisória e cadastrar as contas reais (cada pessoa troca a senha no primeiro acesso).
- [ ] Conferir os formatos (6 e 8 furos, 2.200 e 1.610 por linha), as linhas do forno (46) e os motivos.
- [ ] Informar o inventário inicial (13/08/2026, 18h) e, se for o caso, importar a carga histórica.
- [ ] Entrar com cada perfil e conferir o menu:
  - [ ] Registro de Produção: Lançamentos, Fornadas, Status do Forno, Histórico.
  - [ ] Gestor de Produção: Lançar, Fornadas, Status do Forno, Lançamentos, Estoque, Indicadores.
  - [ ] Gestor Geral: Fornadas, Status do Forno, Estoque, Indicadores.
  - [ ] Administrador: Fornadas, Status do Forno, Lançamentos, Estoque, Administração.
- [ ] Fazer um lançamento de cada etapa, validar, abrir a fornada, lançar um Status do Forno e uma contagem do estoque.
- [ ] Abrir o painel, gerar o PDF e o CSV.
- [ ] Abrir pelo celular e conferir o formulário de lançamento.
- [ ] Tentar abrir `/admin` com um perfil que não é Administrador: deve aparecer "Acesso negado".

## Pontos que ainda precisam de ajuste

- **Criação do primeiro Administrador fora do perfil `dev`:** não existe hoje. Sugestão: criar a conta a partir de duas variáveis de ambiente, só quando o banco não tem nenhum usuário, e com troca de senha obrigatória no primeiro acesso.
- **Limite de tentativas de login:** hoje não há bloqueio depois de várias senhas erradas. Na internet, isso permite tentar senhas sem parar.
- **Acesso do Administrador aos indicadores:** a RN05 diz que ele vê tudo, mas o painel está liberado só para os dois Gestores.
