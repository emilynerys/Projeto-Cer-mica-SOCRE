package br.com.socre.producao.producao;

import br.com.socre.producao.cadastro.Unidade;
import jakarta.persistence.*;
import java.time.*;
import java.time.format.TextStyle;
import java.util.*;

// A firing cycle (RN06), numbered within the month per unit; at most two are in progress (RN08).
@Entity @Table(name = "fornada")
public class Fornada {
    public enum Situacao { EM_ANDAMENTO, CONCLUIDA }
    public enum Marco {
        // ENFORNA_CONCLUIDA is set when the next load opens; INICIO_QUEIMA is estimated and kept only for loads that recorded it.
        ENFORNA_CONCLUIDA("Enforna encerrada", false), INICIO_ESQUENTE("Início do esquente", true),
        INICIO_QUEIMA("Início da queima", false), FIM_QUEIMA("Fim da queima", true);
        private final String descricao; private final boolean manual;
        Marco(String descricao, boolean manual) { this.descricao = descricao; this.manual = manual; }
        public String getDescricao() { return descricao; }
        public boolean isManual() { return manual; }
        public static List<Marco> manuais() { return Arrays.stream(values()).filter(Marco::isManual).toList(); }
    }
    @Id private UUID id;
    @ManyToOne @JoinColumn(name = "id_unidade", nullable = false) private Unidade unidade;
    @Column(nullable = false) private int numero;
    @Column(nullable = false) private LocalDate mes;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private Situacao situacao;
    @Column(name = "enforna_concluida_em") private Instant enfornaConcluidaEm;
    @Column(name = "inicio_esquente") private Instant inicioEsquente;
    @Column(name = "inicio_queima") private Instant inicioQueima;
    @Column(name = "fim_queima") private Instant fimQueima;
    @Column(name = "concluida_em") private Instant concluidaEm;
    @Version private long versao;
    protected Fornada() {}
    public Fornada(Unidade unidade, YearMonth mes, int numero) {
        this.id = UUID.randomUUID(); this.unidade = unidade; this.mes = mes.atDay(1); this.numero = numero;
        this.situacao = Situacao.EM_ANDAMENTO;
    }
    public void registrar(Marco marco, Instant quando) {
        switch (marco) {
            case ENFORNA_CONCLUIDA -> enfornaConcluidaEm = quando;
            case INICIO_ESQUENTE -> inicioEsquente = quando;
            case INICIO_QUEIMA -> inicioQueima = quando;
            case FIM_QUEIMA -> fimQueima = quando;
        }
    }
    public void concluir(Instant agora) { situacao = Situacao.CONCLUIDA; concluidaEm = agora; }
    public boolean isEmAndamento() { return situacao == Situacao.EM_ANDAMENTO; }
    public boolean isRecebendoEnforna() { return isEmAndamento() && enfornaConcluidaEm == null; }
    /** "2ª fornada de outubro/2026" (RN06). */
    public String getIdentificacao() {
        var nomeMes = mes.getMonth().getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR"));
        return numero + "ª fornada de " + nomeMes + "/" + mes.getYear();
    }
    /** "4ª fornada · nov/26", for tags and tabs where the full name does not fit. */
    public String getIdentificacaoCurta() {
        var nomeMes = mes.getMonth().getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-BR")).replace(".", "");
        return numero + "ª fornada · " + nomeMes + "/" + String.valueOf(mes.getYear()).substring(2);
    }
    /** Both firing times marked: required to close the load, so the firing can be analysed. */
    public boolean isHorariosDoFogoMarcados() { return inicioEsquente != null && fimQueima != null; }
    public UUID getId() { return id; }
    public Unidade getUnidade() { return unidade; }
    public int getNumero() { return numero; }
    public LocalDate getMes() { return mes; }
    public Situacao getSituacao() { return situacao; }
    public Instant getEnfornaConcluidaEm() { return enfornaConcluidaEm; }
    public Instant getInicioEsquente() { return inicioEsquente; }
    public Instant getInicioQueima() { return inicioQueima; }
    public Instant getFimQueima() { return fimQueima; }
    public Instant getConcluidaEm() { return concluidaEm; }
    public long getVersao() { return versao; }
}
