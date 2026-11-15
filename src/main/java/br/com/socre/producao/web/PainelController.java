package br.com.socre.producao.web;

import br.com.socre.producao.acesso.UsuarioAutenticado;
import br.com.socre.producao.cadastro.Formato;
import br.com.socre.producao.cadastro.FormatoRepository;
import br.com.socre.producao.cadastro.UnidadeRepository;
import br.com.socre.producao.producao.*;
import java.time.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class PainelController {
    private final MarombaRepository registros; private final UnidadeRepository unidades; private final ProducaoService service;
    private final EnfornaRepository enfornas; private final DesenfornaRepository desenfornas; private final FornadaService fornadas;
    private final FormatoRepository formatos; private final InventarioRepository inventarios; private final Clock clock; private final PanoramaService panorama;
    private final EstoqueService estoque;
    public PainelController(MarombaRepository registros, UnidadeRepository unidades, ProducaoService service, EnfornaRepository enfornas,
            DesenfornaRepository desenfornas, FornadaService fornadas, FormatoRepository formatos, InventarioRepository inventarios, Clock clock,
            PanoramaService panorama, EstoqueService estoque) {
        this.registros = registros; this.unidades = unidades; this.service = service; this.enfornas = enfornas; this.desenfornas = desenfornas;
        this.fornadas = fornadas; this.formatos = formatos; this.inventarios = inventarios; this.clock = clock; this.panorama = panorama; this.estoque = estoque;
    }
    /** What one load produced and how its quality compares with the load before it (in percentage points). */
    public record PorFornada(Balanco balanco, String unidade, Integer ocupacao, Double primeira, Double segunda, Double cru,
            Double variacaoPrimeira, Double variacaoCru) {
        public String setaPrimeira() { return seta(variacaoPrimeira); }
        public String setaCru() { return seta(variacaoCru); }
        /** "▲ 3 p.p." or "▼ 2 p.p."; null when there is nothing to compare. */
        private static String seta(Double variacao) {
            return variacao == null ? null : (variacao >= 0 ? "▲ " : "▼ ") + Math.round(Math.abs(variacao)) + " p.p.";
        }
    }
    private static final int FORNADAS_NO_PAINEL = 6;
    private static final Map<String, String> ETAPAS = etapas();
    private static Map<String, String> etapas() {
        var mapa = new LinkedHashMap<String, String>();
        mapa.put("MAROMBA", "Maromba"); mapa.put("ENFORNA", "Enforna"); mapa.put("DESENFORNA", "Desenforna");
        return mapa;
    }
    // One table row per day, one column per format shown.
    public record Dia(LocalDate data, Map<UUID, Long> porFormato, long total) {}
    /** Validated volume of each stage in the period, for one format or for all of them. */
    public record Etapas(String nome, long maromba, long linhasEnfornadas, long enforna, long linhasDesenfornadas, long primeira, long segunda, long cru) {
        public long acabado() { return primeira + segunda; }
        public long desenfornado() { return primeira + segunda + cru; }
        /** RN19: Maromba minus Enforna. It is a movement, not a stock, so it can be negative. */
        public long patio() { return maromba - enforna; }
        /** Share of a quality (1ª, 2ª or Cru) in what came out of the kiln; null when nothing came out. */
        public Integer percentual(long parte) { return desenfornado() == 0 ? null : (int) Math.round(parte * 100.0 / desenfornado()); }
        Etapas somar(Etapas o) {
            return new Etapas(nome, maromba + o.maromba, linhasEnfornadas + o.linhasEnfornadas, enforna + o.enforna,
                linhasDesenfornadas + o.linhasDesenfornadas, primeira + o.primeira, segunda + o.segunda, cru + o.cru);
        }
    }
    /** One day of the daily chart, in bricks; the stages are drawn side by side and never added (RN07). */
    public record Ponto(LocalDate data, long maromba, long enforna, long primeira, long segunda, long cru) {}
    /** A dashboard card: this period against the previous one of the same length. */
    public record Cartao(String nome, String valor, String detalhe, String tendencia, boolean melhorou) {}
    /** RF20: a ready-made period, as a link that keeps the other filters; alerta flags a month with more 2nd than 1st quality. */
    public record Atalho(String nome, LocalDate inicio, LocalDate fim, String alerta) {}
    /** A card of the top row: the sum of the period and the daily average, each compared with the period before.
     *  bom: true when the change is good news, false when it is bad news, null when there is nothing to judge. */
    public record Kpi(String rotulo, String titulo, String tom, String soma, String media, String unidadeSoma, String unidadeMedia,
            String detalhe, String comparacaoSoma, String comparacaoMedia, String seta, Boolean bom, String ajuda) {}
    /** Desenforna yield of a format: bricks counted per line against the reference per line of the format. */
    public record Rendimento(String formato, long linhas, long contados, Long porLinha, int referencia, Integer percentual,
            Integer primeira, Integer segunda, Integer cru) {}
    /** Share of 1st, 2nd and Cru in what came out of the kiln in a month (or in the chosen period). */
    public record Mensal(String nome, long primeira, long segunda, long cru, Integer pPrimeira, Integer pSegunda, Integer pCru) {
        public boolean inversao() { return segunda > primeira; }
        public boolean vazio() { return primeira + segunda + cru == 0; }
    }
    /** Everything the Indicadores screen and its PDF show for the same filters; diasSemRegistro is null across all units. */
    public record Indicadores(LocalDate inicio, LocalDate fim, UUID unidade, String etapa, UUID formato, List<Formato> formatos, List<Dia> diarios, Map<UUID, Long> totalPorFormato,
            long total, List<Etapas> etapas, Etapas etapasTotal, List<PorFornada> porFornada, List<LocalDate> diasSemRegistro, List<Ponto> serie) {
        public boolean verMaromba() { return etapa == null || etapa.equals("MAROMBA"); }
        public boolean verEnforna() { return etapa == null || etapa.equals("ENFORNA"); }
        public boolean verDesenforna() { return etapa == null || etapa.equals("DESENFORNA"); }
        /** The yard needs both Maromba and Enforna. */
        public boolean verPatio() { return etapa == null; }
        public boolean verFornadas() { return verEnforna() || verDesenforna(); }
    }
    @GetMapping("/painel") String painel(Model model, @AuthenticationPrincipal UsuarioAutenticado p,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) UUID unidade, @RequestParam(required = false) String etapa, @RequestParam(required = false) UUID formato,
            @RequestParam(defaultValue = "false") boolean tv) {
        unidade = unidadeOuUnica(unidade);
        var d = indicadores(inicio, fim, unidade, etapa, formato, p);
        model.addAttribute("d", d);
        // The same length right before, for the arrows of the cards.
        long dias = java.time.temporal.ChronoUnit.DAYS.between(d.inicio(), d.fim()) + 1;
        var anterior = indicadores(d.inicio().minusDays(dias), d.inicio().minusDays(1), unidade, etapa, formato, p);
        model.addAttribute("cartoes", cartoes(d, anterior));
        // The kiln of the unit being looked at (the user's own when none is chosen).
        var pn = panorama.de(unidade != null ? unidade : p.unidadeId());
        var quadro = estoque.quadro(unidades.deTrabalho(unidade).getId());
        resumo(model, d, anterior, unidade, pn, p);
        model.addAttribute("quadro", quadro);
        model.addAttribute("graficos", Json.de(graficos(d, quadro)));
        model.addAttribute("tv", tv);
        model.addAttribute("diarios", d.diarios()); model.addAttribute("inicio", d.inicio()); model.addAttribute("fim", d.fim());
        model.addAttribute("formatos", d.formatos()); model.addAttribute("totalPorFormato", d.totalPorFormato());
        model.addAttribute("total", d.total()); model.addAttribute("etapas", d.etapas()); model.addAttribute("etapasTotal", d.etapasTotal());
        model.addAttribute("unidadeSelecionada", unidade); model.addAttribute("unidades", unidades.findAllByOrderByNome());
        model.addAttribute("porFornada", d.porFornada()); model.addAttribute("diasSemRegistro", d.diasSemRegistro());
        model.addAttribute("etapaSelecionada", d.etapa()); model.addAttribute("formatoSelecionado", formato);
        model.addAttribute("opcoesEtapa", ETAPAS); model.addAttribute("opcoesFormato", formatos.findAllByOrderByNome());
        model.addAttribute("atalhos", atalhos(unidade, formato, p));
        model.addAttribute("panorama", pn);
        return "painel";
    }
    /** RF27: the screen as a file, with the same filters. */
    @GetMapping("/painel/relatorio.pdf") ResponseEntity<byte[]> relatorio(@AuthenticationPrincipal UsuarioAutenticado p,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) UUID unidade, @RequestParam(required = false) String etapa, @RequestParam(required = false) UUID formato) {
        unidade = unidadeOuUnica(unidade);
        String nomeUnidade = unidade == null ? "Todas as unidades"
            : unidades.findById(unidade).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)).getNome();
        var d = indicadores(inicio, fim, unidade, etapa, formato, p);
        var filtros = new ArrayList<String>();
        if (d.etapa() != null) filtros.add("Etapa: " + ETAPAS.get(d.etapa()));
        if (formato != null) filtros.add("Formato: " + formatos.findById(formato).map(Formato::getNome).orElse("—"));
        var arquivo = ContentDisposition.attachment().filename("indicadores-" + d.inicio() + "-a-" + d.fim() + ".pdf").build();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).header(HttpHeaders.CONTENT_DISPOSITION, arquivo.toString())
            .body(RelatorioPainelPdf.gerar(d, nomeUnidade, String.join("   ·   ", filtros), p.nome(), clock.instant()));
    }
    /** With a single unit there is nothing to choose, and the days without records can already be shown. */
    private UUID unidadeOuUnica(UUID unidade) {
        if (unidade != null) return unidade;
        var todas = unidades.findAllByOrderByNome();
        return todas.size() == 1 ? todas.getFirst().getId() : null;
    }
    private Indicadores indicadores(LocalDate inicio, LocalDate fim, UUID unidade, String etapa, UUID formato, UsuarioAutenticado p) {
        if (inicio == null) inicio = service.hoje().withDayOfMonth(1);
        if (fim == null) fim = service.hoje();
        ProducaoController.validarPeriodo(inicio, fim);
        // "Todas" arrives as an empty value.
        if (etapa != null && etapa.isBlank()) etapa = null;
        if (etapa != null && !ETAPAS.containsKey(etapa)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha uma etapa da lista.");
        var porDia = new TreeMap<LocalDate, Map<UUID, Long>>();
        var totalPorFormato = new HashMap<UUID, Long>();
        for (var t : registros.totais(inicio, fim, unidade)) {
            if (formato != null && !formato.equals(t.getFormato())) continue;
            porDia.computeIfAbsent(t.getData(), d -> new HashMap<>()).put(t.getFormato(), t.getQuantidade());
            totalPorFormato.merge(t.getFormato(), t.getQuantidade(), Long::sum);
        }
        var diarios = porDia.entrySet().stream()
            .map(e -> new Dia(e.getKey(), e.getValue(), e.getValue().values().stream().mapToLong(Long::longValue).sum())).toList();
        var etapas = new ArrayList<Etapas>();
        var mostrados = new ArrayList<Formato>();
        var enfornados = enfornas.consultar(inicio, fim, null, unidade, Situacao.VALIDADO);
        var desenfornados = desenfornas.consultar(inicio, fim, null, unidade, Situacao.VALIDADO);
        for (var f : formatos.findAllByOrderByNome()) {
            var id = f.getId();
            if (formato != null && !id.equals(formato)) continue;
            var en = enfornados.stream().filter(e -> e.getFormato().getId().equals(id)).toList();
            var de = desenfornados.stream().filter(d -> d.getFormato().getId().equals(id)).toList();
            // A format taken out of use leaves the forms, but what it produced still counts.
            if (!f.isAtivo() && !id.equals(formato) && en.isEmpty() && de.isEmpty() && !totalPorFormato.containsKey(id)) continue;
            mostrados.add(f);
            etapas.add(new Etapas(f.getNome(), totalPorFormato.getOrDefault(id, 0L),
                en.stream().mapToLong(Enforna::getLinhas).sum(), en.stream().mapToLong(Enforna::getQuantidade).sum(),
                de.stream().mapToLong(Desenforna::getLinhas).sum(), de.stream().mapToLong(Desenforna::getPrimeira).sum(),
                de.stream().mapToLong(Desenforna::getSegunda).sum(), de.stream().mapToLong(Desenforna::getCru).sum()));
        }
        var porFornada = new ArrayList<PorFornada>();
        for (var u : unidades.findAllByOrderByNome())
            if (unidade == null || u.getId().equals(unidade)) porFornada.addAll(ultimasFornadas(u.getId(), u.getNome(), EnfornaService.capacidade(u), formato, p));
        List<LocalDate> diasSemRegistro = null;
        if (unidade != null) {
            var presentes = new HashSet<>(registros.datasRegistradas(inicio, fim, unidade));
            var limite = fim.isBefore(service.hoje()) ? fim : service.hoje();
            diasSemRegistro = inicio.isAfter(limite) ? List.of() : inicio.datesUntil(limite.plusDays(1)).filter(d -> !presentes.contains(d)).toList();
        }
        var porData = new TreeMap<LocalDate, long[]>();
        for (var dia = inicio; !dia.isAfter(fim); dia = dia.plusDays(1)) porData.put(dia, new long[5]);
        diarios.forEach(x -> porData.get(x.data())[0] += x.total());
        enfornados.stream().filter(e -> formato == null || e.getFormato().getId().equals(formato)).forEach(e -> porData.get(e.getData())[1] += e.getQuantidade());
        desenfornados.stream().filter(x -> formato == null || x.getFormato().getId().equals(formato)).forEach(x -> {
            var dia = porData.get(x.getData()); dia[2] += x.getPrimeira(); dia[3] += x.getSegunda(); dia[4] += x.getCru(); });
        var serie = porData.entrySet().stream().map(e -> new Ponto(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3], e.getValue()[4])).toList();
        return new Indicadores(inicio, fim, unidade, etapa, formato, mostrados, diarios, totalPorFormato,
            totalPorFormato.values().stream().mapToLong(Long::longValue).sum(), etapas,
            etapas.stream().reduce(new Etapas("Total", 0, 0, 0, 0, 0, 0, 0), Etapas::somar), porFornada, diasSemRegistro, serie);
    }
    private static final TemplateAdvice.Formatos FMT = new TemplateAdvice.Formatos();
    /** Maromba, Enforna, finished output and share of 1st quality, each against the previous period. */
    private static List<Cartao> cartoes(Indicadores d, Indicadores antes) {
        var t = d.etapasTotal(); var a = antes.etapasTotal();
        Integer q = t.percentual(t.primeira()), qa = a.percentual(a.primeira());
        return List.of(
            volume("Maromba", d.total(), antes.total()),
            volume("Enforna", t.enforna(), a.enforna()),
            volume("Desenforna (1ª + 2ª)", t.acabado(), a.acabado()),
            new Cartao("1ª qualidade", q == null ? "—" : q + "%", "do que saiu do forno",
                q == null || qa == null ? "sem comparação" : (q >= qa ? "▲ " : "▼ ") + Math.abs(q - qa) + " p.p. no período anterior", q != null && qa != null && q >= qa));
    }
    private static Cartao volume(String nome, long agora, long antes) {
        String tendencia = antes == 0 ? "sem comparação" : (agora >= antes ? "▲ " : "▼ ") + Math.round(Math.abs(agora - antes) * 100.0 / antes) + "% no período anterior";
        return new Cartao(nome, FMT.milheiros(agora), "milheiros", tendencia, antes != 0 && agora >= antes);
    }
    /** What the charts draw, in thousands of bricks, read by app.js. */
    private Map<String, Object> graficos(Indicadores d, EstoqueService.Quadro q) {
        var g = new LinkedHashMap<String, Object>();
        var rotulo = java.time.format.DateTimeFormatter.ofPattern("dd/MM");
        g.put("dias", d.serie().stream().map(x -> x.data().format(rotulo)).toList());
        g.put("maromba", d.serie().stream().map(x -> mil(x.maromba())).toList());
        g.put("enforna", d.serie().stream().map(x -> mil(x.enforna())).toList());
        g.put("primeiraDia", d.serie().stream().map(x -> mil(x.primeira())).toList());
        g.put("segundaDia", d.serie().stream().map(x -> mil(x.segunda())).toList());
        // RN19 by week: Maromba against Enforna.
        var semanas = new TreeMap<LocalDate, long[]>();
        d.serie().forEach(x -> { var s = semanas.computeIfAbsent(x.data().with(DayOfWeek.MONDAY), k -> new long[4]);
            s[0] += x.maromba(); s[1] += x.enforna(); s[2] += x.primeira(); s[3] += x.segunda(); });
        g.put("semanas", semanas.keySet().stream().map(x -> "sem. " + x.format(rotulo)).toList());
        g.put("patioMaromba", semanas.values().stream().map(x -> mil(x[0])).toList());
        g.put("patioEnforna", semanas.values().stream().map(x -> mil(x[1])).toList());
        g.put("semanaPrimeira", semanas.values().stream().map(x -> mil(x[2])).toList());
        g.put("semanaSegunda", semanas.values().stream().map(x -> mil(x[3])).toList());
        // Quality of the last loads, oldest first, from what was counted at the Desenforna.
        var fornadasComSaida = new ArrayList<>(d.porFornada().stream().filter(f -> f.primeira() != null).toList());
        Collections.reverse(fornadasComSaida);
        g.put("fornadas", fornadasComSaida.stream().map(f -> f.balanco().fornada().getNumero() + "ª " + f.balanco().fornada().getMes().getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.forLanguageTag("pt-BR"))).toList());
        g.put("primeira", fornadasComSaida.stream().map(f -> umaCasa(f.primeira())).toList());
        g.put("segunda", fornadasComSaida.stream().map(f -> umaCasa(f.segunda())).toList());
        g.put("cru", fornadasComSaida.stream().map(f -> umaCasa(f.cru())).toList());
        // Gauges: quality of the period, occupation of the load being filled, speed of the last measured firing.
        var t = d.etapasTotal();
        g.put("qualidade", t.percentual(t.primeira()));
        g.put("qualidadeMedia", fornadasComSaida.isEmpty() ? null : umaCasa(fornadasComSaida.stream().mapToDouble(PorFornada::primeira).average().orElse(0)));
        g.put("ocupacao", d.porFornada().stream().filter(f -> f.balanco().fornada().isRecebendoEnforna()).map(PorFornada::ocupacao).filter(Objects::nonNull).findFirst().orElse(null));
        var velocidades = d.porFornada().stream().map(f -> f.balanco().linhasPor24h()).filter(Objects::nonNull).toList();
        g.put("velocidade", velocidades.isEmpty() ? null : umaCasa(velocidades.getFirst()));
        g.put("velocidadeMedia", velocidades.isEmpty() ? null : umaCasa(velocidades.stream().mapToDouble(Double::doubleValue).average().orElse(0)));
        // Burnt brick stock: yard count and Assado lines of the last map.
        var rotulos = new ArrayList<String>(); var patio = new ArrayList<Double>(); var forno = new ArrayList<Double>();
        for (var l : q.linhas()) {
            rotulos.add(l.formato().getSigla() + " 1ª"); patio.add(mil(l.patioPrimeira() == null ? 0 : l.patioPrimeira())); forno.add(mil(l.forno()));
            rotulos.add(l.formato().getSigla() + " 2ª"); patio.add(mil(l.patioSegunda() == null ? 0 : l.patioSegunda())); forno.add(0.0);
        }
        g.put("estoqueRotulos", rotulos); g.put("estoquePatio", patio); g.put("estoqueForno", forno);
        // Every load shown, oldest first: occupation, firing speed and what went in against what came out.
        var todas = new ArrayList<>(d.porFornada());
        Collections.reverse(todas);
        g.put("fornadasTodas", todas.stream().map(f -> rotuloFornada(f.balanco().fornada())).toList());
        g.put("ocupacaoFornadas", todas.stream().map(f -> f.ocupacao() == null ? null : Math.min(100, f.ocupacao())).toList());
        g.put("velocidadeFornadas", todas.stream().map(f -> umaCasa(f.balanco().linhasPor24h())).toList());
        g.put("velocidadeReferencia", VELOCIDADE_REFERENCIA);
        g.put("horasEsquente", todas.stream().map(f -> umaCasa(f.balanco().horasEsquente())).toList());
        g.put("horasQueima", todas.stream().map(f -> umaCasa(f.balanco().horasQueima())).toList());
        g.put("entrouFornadas", todas.stream().map(f -> mil(f.balanco().tijolosEnfornados())).toList());
        g.put("saiuFornadas", todas.stream().map(f -> mil(f.balanco().tijolosDesenfornados())).toList());
        // What came out of the kiln in the period, in thousands, and the share of each quality per format.
        g.put("totalPrimeira", mil(t.primeira())); g.put("totalSegunda", mil(t.segunda())); g.put("totalCru", mil(t.cru()));
        var comSaida = d.etapas().stream().filter(e -> e.desenfornado() > 0).toList();
        g.put("formatosNomes", comSaida.stream().map(Etapas::nome).toList());
        g.put("formatoPrimeira", comSaida.stream().map(e -> e.percentual(e.primeira())).toList());
        g.put("formatoSegunda", comSaida.stream().map(e -> e.percentual(e.segunda())).toList());
        g.put("formatoCru", comSaida.stream().map(e -> e.percentual(e.cru())).toList());
        return g;
    }
    private static String rotuloFornada(Fornada f) {
        return f.getNumero() + "ª " + f.getMes().getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.forLanguageTag("pt-BR"));
    }
    private static double mil(long tijolos) { return Math.round(tijolos / 100.0) / 10.0; }
    private static Double umaCasa(Double v) { return v == null ? null : Math.round(v * 10) / 10.0; }
    /** Today, this week, this month and everything since the initial inventory (at most the one year the filter accepts). */
    private List<Atalho> atalhos(UUID unidade, UUID formato, UsuarioAutenticado p) {
        var hoje = service.hoje();
        var mesPassado = hoje.minusMonths(1).withDayOfMonth(1);
        var fimMesPassado = hoje.withDayOfMonth(1).minusDays(1);
        var qualidadeMesPassado = mensal(indicadores(mesPassado, fimMesPassado, unidade, null, formato, p), nomeMes(mesPassado));
        String alerta = qualidadeMesPassado.inversao() ? "2ª maior que 1ª" : null;
        var umAno = hoje.minusYears(1);
        var desde = unidades.findAllByOrderByNome().stream().filter(u -> unidade == null || u.getId().equals(unidade))
            .flatMap(u -> inventarios.referencia(u.getId()).stream()).map(r -> LocalDate.ofInstant(r, RegistroApoio.FUSO))
            .min(Comparator.naturalOrder()).orElse(hoje.withDayOfYear(1));
        return List.of(new Atalho("Hoje", hoje, hoje, null), new Atalho("Esta semana", hoje.with(DayOfWeek.MONDAY), hoje, null),
            new Atalho("Este mês (" + nomeMes(hoje) + ")", hoje.withDayOfMonth(1), hoje, null),
            new Atalho("Mês passado (" + nomeMes(mesPassado) + ")", mesPassado, fimMesPassado, alerta),
            new Atalho("Acumulado", desde.isBefore(umAno) ? umAno : desde, hoje, null));
    }
    /** The most recent loads of a unit, newest first, each compared with the one opened before it. */
    private List<PorFornada> ultimasFornadas(UUID unidade, String nome, int capacidade, UUID formato, UsuarioAutenticado p) {
        // One extra load is read only to compare the oldest one shown.
        var balancos = fornadas.recentes(unidade, FORNADAS_NO_PAINEL + 1).stream().map(f -> fornadas.balanco(f.getId(), p)).toList();
        var lista = new ArrayList<PorFornada>();
        for (int i = 0; i < Math.min(FORNADAS_NO_PAINEL, balancos.size()); i++) {
            // RF28: the occupation is of the whole load, even when one format is being looked at.
            Integer ocupacao = capacidade <= 0 ? null : (int) Math.round(balancos.get(i).linhasEnfornadas() * 100.0 / capacidade);
            var b = doFormato(balancos.get(i), formato);
            var anterior = i + 1 < balancos.size() ? doFormato(balancos.get(i + 1), formato) : null;
            Double primeira = b.percentual(b.primeira()), cru = b.percentual(b.cru());
            lista.add(new PorFornada(b, nome, ocupacao, primeira, b.percentual(b.segunda()), cru,
                variacao(primeira, anterior == null ? null : anterior.percentual(anterior.primeira())),
                variacao(cru, anterior == null ? null : anterior.percentual(anterior.cru()))));
        }
        return lista;
    }
    private static Balanco doFormato(Balanco b, UUID formato) {
        if (formato == null) return b;
        return new Balanco(b.fornada(), b.formatos().stream().filter(x -> x.formato().getId().equals(formato)).toList(), b.horasEsquente(), b.horasQueima(), b.queimaEstimada());
    }
    private static Double variacao(Double atual, Double anterior) { return atual == null || anterior == null ? null : atual - anterior; }

    // ---- Comparisons of the Indicadores screen (decided on 11/11/2026: no targets, only comparisons with the factory's own past) ----

    private static final Locale PT = Locale.forLanguageTag("pt-BR");
    /** Reference speed given at the field visit of 06/10/2026: about 15 lines every 24 hours. */
    static final double VELOCIDADE_REFERENCIA = 15.0;
    private static String nomeMes(LocalDate dia) {
        var nome = dia.getMonth().getDisplayName(java.time.format.TextStyle.FULL, PT);
        return nome.substring(0, 1).toUpperCase(PT) + nome.substring(1);
    }
    /** "128,4" (thousands of bricks, one decimal). */
    private static String umaCasaMil(double tijolos) {
        var f = java.text.NumberFormat.getNumberInstance(PT); f.setMinimumFractionDigits(1); f.setMaximumFractionDigits(1);
        return f.format(tijolos / 1000.0);
    }
    private static Integer pct(long parte, long todo) { return todo == 0 ? null : (int) Math.round(parte * 100.0 / todo); }
    static Mensal mensal(Indicadores d, String nome) {
        var t = d.etapasTotal();
        return new Mensal(nome, t.primeira(), t.segunda(), t.cru(), t.percentual(t.primeira()), t.percentual(t.segunda()), t.percentual(t.cru()));
    }
    /** Everything the new screen adds: cards with sum and average, the summary sentence, kiln bars, yield, monthly quality and the loads table. */
    private void resumo(Model model, Indicadores d, Indicadores anterior, UUID unidade, PanoramaService.Panorama pn, UsuarioAutenticado p) {
        var hoje = service.hoje();
        var ate = d.fim().isAfter(hoje) ? hoje : d.fim();
        long dias = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(d.inicio(), ate) + 1);
        long diasAnterior = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(anterior.inicio(), anterior.fim()) + 1);
        var t = d.etapasTotal(); var a = anterior.etapasTotal();
        long prontos = t.acabado();

        // Loads closed in the period, and in the calendar month before the start of the period.
        var mesAnterior = d.inicio().withDayOfMonth(1).minusMonths(1);
        var todas = new ArrayList<Fornada>();
        for (var u : unidades.findAllByOrderByNome()) if (unidade == null || u.getId().equals(unidade)) todas.addAll(fornadas.recentes(u.getId(), 80));
        java.util.function.Function<Fornada, LocalDate> fechadaEm = f -> LocalDate.ofInstant(f.getConcluidaEm(), RegistroApoio.FUSO);
        long fechadas = todas.stream().filter(f -> !f.isEmAndamento() && f.getConcluidaEm() != null
            && !fechadaEm.apply(f).isBefore(d.inicio()) && !fechadaEm.apply(f).isAfter(d.fim())).count();
        long fechadasMesAnterior = todas.stream().filter(f -> !f.isEmAndamento() && f.getConcluidaEm() != null
            && YearMonth.from(fechadaEm.apply(f)).equals(YearMonth.from(mesAnterior))).count();
        long fechadasAntes = todas.stream().filter(f -> !f.isEmAndamento() && f.getConcluidaEm() != null
            && !fechadaEm.apply(f).isBefore(anterior.inicio()) && !fechadaEm.apply(f).isAfter(anterior.fim())).count();
        // A calendar month is compared with the month before; any other period with the same number of days before it.
        model.addAttribute("comparacaoFornadas", periodoEhMes(d)
            ? nomeMes(mesAnterior) + " fechou " + fechadasMesAnterior + (fechadasMesAnterior == 1 ? " fornada" : " fornadas")
            : fechadasAntes + (fechadasAntes == 1 ? " fechada" : " fechadas") + " no período anterior");

        var kpis = new ArrayList<Kpi>();
        if (d.verMaromba()) kpis.add(kpi("1. Maromba", "Tijolo cru", "azul", d.total(), anterior.total(), dias, diasAnterior,
            fmtInt(d.total()) + " tijolos crus", true,
            "Tijolo cru que saiu da maromba no período. Ele ainda vai secar no pátio antes de ir para o forno."));
        if (d.verEnforna()) kpis.add(kpi("2. Entrada no forno", "Enforna", "laranja", t.enforna(), a.enforna(), dias, diasAnterior,
            fmtInt(t.enforna()) + " tijolos · " + t.linhasEnfornadas() + " linhas", true,
            "Tijolo que entrou no forno para queimar, contado pelas linhas."));
        if (d.verDesenforna()) {
            kpis.add(kpi("3. Produto acabado", "1ª qualidade", "verde", t.primeira(), a.primeira(), dias, diasAnterior,
                (pct(t.primeira(), prontos) == null ? "—" : pct(t.primeira(), prontos) + "%") + " dos prontos (1ª + 2ª)", true,
                "Tijolo bom que saiu do forno. Quanto maior a porcentagem de 1ª, melhor foi a queima."));
            kpis.add(kpi("4. Produto acabado", "2ª qualidade", "amarelo", t.segunda(), a.segunda(), dias, diasAnterior,
                (pct(t.segunda(), prontos) == null ? "—" : pct(t.segunda(), prontos) + "%") + " dos prontos (1ª + 2ª)", false,
                "Tijolo com defeito que ainda é vendido, por preço menor. Se a 2ª sobe, vale ver o que aconteceu na queima."));
        }
        model.addAttribute("kpis", kpis);
        model.addAttribute("fornadasFechadas", fechadas);
        model.addAttribute("fornadasMesAnterior", fechadasMesAnterior);
        model.addAttribute("nomeMesAnterior", nomeMes(mesAnterior));
        model.addAttribute("emAndamento", pn.abertas());
        model.addAttribute("diasPeriodo", dias);

        // Kiln: occupation of the load being filled, speed of the last measured firing, yield of the Desenforna.
        var enchendo = pn.paraEnforna();
        Integer linhasOcupadas = null; int capacidade = EnfornaService.capacidade(pn.unidade());
        if (enchendo != null) linhasOcupadas = fornadas.balanco(enchendo.fornada().getId(), p).linhasEnfornadas();
        model.addAttribute("enchendo", enchendo); model.addAttribute("linhasOcupadas", linhasOcupadas); model.addAttribute("capacidade", capacidade);
        model.addAttribute("ocupacaoPct", linhasOcupadas == null || capacidade <= 0 ? null : Math.min(100, (int) Math.round(linhasOcupadas * 100.0 / capacidade)));
        var medida = d.porFornada().stream().filter(f -> f.balanco().linhasPor24h() != null).findFirst().orElse(null);
        Double velocidade = medida == null ? null : Math.round(medida.balanco().linhasPor24h() * 10) / 10.0;
        model.addAttribute("velocidade", velocidade);
        model.addAttribute("velocidadeFornada", medida == null ? null : medida.balanco().fornada().getIdentificacaoCurta());
        model.addAttribute("velocidadeReferencia", VELOCIDADE_REFERENCIA);
        model.addAttribute("velocidadePct", velocidade == null ? null : (int) Math.min(100, Math.round(velocidade * 100 / 20.0)));

        var rendimentos = new ArrayList<Rendimento>();
        for (int i = 0; i < d.formatos().size(); i++) {
            var f = d.formatos().get(i); var e = d.etapas().get(i);
            long contados = e.desenfornado();
            Long porLinha = e.linhasDesenfornadas() == 0 ? null : Math.round((double) contados / e.linhasDesenfornadas());
            Integer percentual = porLinha == null || f.getTijolosPorLinha() == 0 ? null : (int) Math.round(porLinha * 100.0 / f.getTijolosPorLinha());
            rendimentos.add(new Rendimento(f.getNome(), e.linhasDesenfornadas(), contados, porLinha, f.getTijolosPorLinha(), percentual,
                e.percentual(e.primeira()), e.percentual(e.segunda()), e.percentual(e.cru())));
        }
        model.addAttribute("rendimentos", rendimentos);
        model.addAttribute("notaFormatos", notaFormatos(rendimentos));

        // Quality: this period against the calendar month before it, and the most recent load where the 2nd passed the 1st.
        var atual = mensal(d, periodoEhMes(d) ? nomeMes(d.inicio()) : "Período escolhido");
        var passado = mensal(indicadores(mesAnterior, mesAnterior.withDayOfMonth(mesAnterior.lengthOfMonth()), unidade, null, d.formato(), p), nomeMes(mesAnterior));
        model.addAttribute("qualidadeAtual", atual); model.addAttribute("qualidadePassada", passado);
        var invertida = d.porFornada().stream().filter(f -> f.balanco().segunda() > f.balanco().primeira()).findFirst().orElse(null);
        model.addAttribute("fornadaInvertida", invertida);
        model.addAttribute("textoInversao", invertida == null ? null : textoInversao(invertida, d.porFornada()));

        // One sentence that tells the period, for whoever does not want to read charts.
        var frase = new StringBuilder("Status do Forno: " + pn.fase().substring(0, 1).toLowerCase(PT) + pn.fase().substring(1));
        if (velocidade != null) frase.append(" (ritmo de ").append(String.format(PT, "%.1f", velocidade)).append(" linhas a cada 24 h)");
        frase.append(". ");
        frase.append(fechadas == 0 ? "Nenhuma fornada foi fechada no período" : fechadas == 1 ? "Foi fechada 1 fornada no período" : "Foram fechadas " + fechadas + " fornadas no período");
        if (prontos > 0) frase.append(", e saíram do forno ").append(umaCasaMil(t.primeira())).append(" milheiros de 1ª qualidade (").append(pct(t.primeira(), prontos))
            .append("%) e ").append(umaCasaMil(t.segunda())).append(" milheiros de 2ª qualidade (").append(pct(t.segunda(), prontos)).append("%)");
        frase.append(".");
        if (atual.inversao()) frase.append(" Atenção: saiu mais 2ª qualidade do que 1ª.");
        model.addAttribute("sintese", frase.toString());
    }
    private static boolean periodoEhMes(Indicadores d) {
        return d.inicio().getDayOfMonth() == 1 && YearMonth.from(d.inicio()).equals(YearMonth.from(d.fim()));
    }
    private static String fmtInt(long v) { return FMT.inteiro(v); }
    private static Kpi kpi(String rotulo, String titulo, String tom, long atual, long antes, long dias, long diasAntes, String detalhe, boolean subirEhBom, String ajuda) {
        double media = (double) atual / dias, mediaAntes = (double) antes / diasAntes;
        long diff = atual - antes; double diffMedia = media - mediaAntes;
        String seta = diff > 0 ? "▲" : diff < 0 ? "▼" : "=";
        Boolean bom = diff == 0 || antes == 0 ? null : (diff > 0) == subirEhBom;
        String cs, cm;
        if (antes == 0 && atual == 0) { cs = "sem produção nos dois períodos"; cm = cs; seta = "="; }
        else if (antes == 0) { cs = "período anterior sem produção"; cm = cs; seta = "="; }
        else {
            cs = (diff >= 0 ? "+" : "−") + umaCasaMil(Math.abs(diff)) + " mil vs. período anterior";
            cm = (diffMedia >= 0 ? "+" : "−") + umaCasaMil(Math.abs(diffMedia)) + " mil/dia vs. período anterior";
        }
        return new Kpi(rotulo, titulo, tom, umaCasaMil(atual), umaCasaMil(media), "milheiros", "milheiros/dia", detalhe, cs, cm, seta, bom, ajuda);
    }
    private static String textoInversao(PorFornada f, List<PorFornada> todas) {
        var b = f.balanco();
        var texto = new StringBuilder("Na " + b.fornada().getIdentificacao() + ", a 2ª qualidade (" + umaCasaMil(b.segunda()) + " milheiros · " + pctD(f.segunda())
            + ") foi maior que a 1ª qualidade (" + umaCasaMil(b.primeira()) + " milheiros · " + pctD(f.primeira()) + "), com "
            + umaCasaMil(b.cru()) + " milheiros de Cru (" + pctD(f.cru()) + ").");
        int i = todas.indexOf(f);
        if (i > 0) {
            var depois = todas.get(i - 1);
            if (depois.primeira() != null && depois.balanco().primeira() >= depois.balanco().segunda())
                texto.append(" Na fornada seguinte (").append(depois.balanco().fornada().getIdentificacao()).append("), a 1ª voltou a ").append(pctD(depois.primeira())).append(".");
        }
        texto.append(" Vale conversar com o forneiro sobre a lenha, o fogo e a umidade do tijolo dessa fornada.");
        return texto.toString();
    }
    private static String pctD(Double v) { return v == null ? "—" : Math.round(v) + "%"; }
    /** A plain comparison of the two formats, only when the numbers allow it. */
    private static String notaFormatos(List<Rendimento> r) {
        var com = r.stream().filter(x -> x.percentual() != null).toList();
        if (com.size() < 2) return null;
        var pior = com.stream().min(Comparator.comparing(Rendimento::percentual)).orElseThrow();
        var melhor = com.stream().max(Comparator.comparing(Rendimento::percentual)).orElseThrow();
        if (pior.percentual().equals(melhor.percentual())) return "Os formatos renderam o mesmo por linha no período.";
        var texto = "O " + pior.formato() + " rendeu menos por linha (" + pior.percentual() + "% da referência) do que o "
            + melhor.formato() + " (" + melhor.percentual() + "%)";
        if (pior.segunda() != null && melhor.segunda() != null && pior.segunda() > melhor.segunda())
            texto += " e teve mais 2ª qualidade (" + pior.segunda() + "% contra " + melhor.segunda() + "%)";
        return texto + ". Pode ser quebra ou a linha levando menos tijolo do que a referência.";
    }
}
