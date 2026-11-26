"use strict";

document.querySelectorAll("[data-toggle-password]").forEach(button => {
  button.addEventListener("click", () => {
    const input = document.getElementById(button.getAttribute("aria-controls"));
    const visible = input.type === "password";
    input.type = visible ? "text" : "password";
    button.textContent = visible ? "Ocultar" : "Mostrar";
    button.setAttribute("aria-pressed", String(visible));
  });
});

document.querySelectorAll("[data-logout]").forEach(form => form.addEventListener("submit", () => {
  try {
    Object.keys(sessionStorage).filter(key => key.startsWith("socre.maromba.")).forEach(key => sessionStorage.removeItem(key));
  } catch { /* Storage can be disabled on shared browsers. */ }
}));

const form = document.getElementById("production-form");
if (form) {
  const quantities = [...form.querySelectorAll("[data-formato]")];
  const fields = ["data", "chaveEnvio", "versao", ...quantities.map(input => input.name)];
  const draftKey = form.dataset.draftKey;
  const error = document.getElementById("form-error");
  const fill = document.getElementById("fill-section");
  const review = document.getElementById("review-section");
  const save = document.getElementById("save-button");
  const field = name => form.elements.namedItem(name);
  const message = text => { error.textContent = text; error.hidden = false; error.scrollIntoView({block:"center"}); };
  const persist = () => {
    try { sessionStorage.setItem(draftKey, JSON.stringify(Object.fromEntries(fields.map(name => [name, field(name).value])))); }
    catch { /* A storage failure must not prevent a server save. */ }
  };
  try {
    const draft = JSON.parse(sessionStorage.getItem(draftKey));
    if (draft && fields.every(name => typeof draft[name] === "string")) {
      // Keep the draft's version: a changed server record must produce a conflict, never be overwritten.
      fields.forEach(name => { field(name).value = draft[name]; });
      document.getElementById("draft-notice").hidden = false;
    }
  } catch { /* Ignore an unavailable or malformed draft. */ }
  form.addEventListener("input", persist);
  document.getElementById("discard-draft").addEventListener("click", () => {
    try { sessionStorage.removeItem(draftKey); } catch { /* Optional storage. */ }
    window.location.reload();
  });
  const showReview = () => {
    if (!form.reportValidity()) return;
    if (quantities.reduce((total, input) => total + Number(input.value), 0) <= 0) {
      message("Informe a produção de pelo menos um formato. Um dia sem lançamento não é considerado produção zero.");
      return;
    }
    error.hidden = true;
    document.getElementById("review-date").textContent = field("data").value.split("-").reverse().join("/");
    const number = new Intl.NumberFormat("pt-BR");
    quantities.forEach(input => {
      const value = Number(input.value);
      document.getElementById("review-" + input.dataset.formato).textContent =
        value === 0 ? "sem produção (não gera registro)" : number.format(value) + " tijolos";
    });
    fill.hidden = true; review.hidden = false;
    document.getElementById("step-fill").classList.remove("active");
    document.getElementById("step-review").classList.add("active");
    persist(); save.focus();
  };
  document.getElementById("review-button").addEventListener("click", showReview);
  document.getElementById("edit-button").addEventListener("click", () => {
    fill.hidden = false; review.hidden = true;
    document.getElementById("step-fill").classList.add("active");
    document.getElementById("step-review").classList.remove("active");
    field("data").focus();
  });
  form.addEventListener("submit", async event => {
    event.preventDefault();
    if (review.hidden) { showReview(); return; }
    if (save.disabled) return;
    persist(); error.hidden = true; save.disabled = true; save.textContent = "Salvando…";
    document.getElementById("edit-button").disabled = true;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 20000);
    try {
      const response = await fetch(form.action, {method:"POST", body:new FormData(form), headers:{Accept:"application/json"}, signal:controller.signal, credentials:"same-origin"});
      if (response.redirected || response.status === 401 || response.status === 403) {
        message("Sua sessão precisa ser renovada. Entre novamente e reabra este formulário na mesma aba para recuperar o rascunho.");
        return;
      }
      const result = response.headers.get("content-type")?.includes("application/json") ? await response.json() : null;
      if (response.ok && result?.redirect) {
        try { sessionStorage.removeItem(draftKey); } catch { /* Optional storage. */ }
        window.location.assign(result.redirect);
      } else {
        message(result?.message || "Não foi possível salvar. Seus dados continuam preenchidos; confira os valores e tente novamente.");
      }
    } catch {
      message("Não foi possível confirmar o envio. Seus dados foram mantidos nesta aba. Quando a conexão voltar, tente salvar novamente: o mesmo envio não será duplicado.");
    } finally {
      clearTimeout(timer); save.disabled = false; save.textContent = "Confirmar e salvar";
      document.getElementById("edit-button").disabled = false;
    }
  });
}

// Enforna: the total follows lines × bricks per line until the user types a different total (RN12).
document.querySelectorAll("[data-enforna-item]").forEach(block => {
  // The bricks per line come from an input (Enforna) or from the format itself (initial inventory).
  const lines = block.querySelector("[data-linhas]"), perLine = block.querySelector("[data-por-linha]"), total = block.querySelector("[data-total]");
  const product = () => (Number(lines.value) || 0) * (Number(perLine ? perLine.value : block.dataset.tijolosPorLinha) || 0);
  let manual = total.value !== "" && Number(total.value) !== product();
  const update = () => { if (!manual) total.value = lines.value === "" ? "" : product(); };
  lines.addEventListener("input", update); if (perLine) perLine.addEventListener("input", update);
  total.addEventListener("input", () => { manual = total.value !== "" && Number(total.value) !== product(); });
  update();
});

// Enforna: lines in the kiln with this entry, adding every format, against the capacity.
const gauge = document.querySelector("[data-capacidade]");
if (gauge) {
  const capacity = Number(gauge.dataset.capacidade), taken = Number(gauge.dataset.ocupadas);
  const lineInputs = [...document.querySelectorAll("[data-enforna-item] [data-linhas]")];
  const update = () => {
    const total = taken + lineInputs.reduce((sum, input) => sum + (Number(input.value) || 0), 0);
    gauge.querySelector("[data-ocupacao]").textContent = total + " de " + capacity + " linhas ocupadas";
    gauge.querySelector("[data-restantes]").textContent = total > capacity ? "passou " + (total - capacity) + " do limite" : "cabem mais " + (capacity - total);
    gauge.classList.toggle("over", total > capacity);
  };
  lineInputs.forEach(input => input.addEventListener("input", update)); update();
}

// A zero already in a number field is selected on focus, so typing replaces it.
document.querySelectorAll("input[type=number]").forEach(input => {
  input.addEventListener("focus", () => { if (input.value === "0") input.select(); });
  input.addEventListener("mouseup", event => { if (input.value === "0") event.preventDefault(); });
});

// Desenforna: shows 1ª + 2ª + Cru of each format.
document.querySelectorAll("[data-desenforna-item]").forEach(block => {
  const parts = [...block.querySelectorAll("[data-soma]")], out = block.querySelector("[data-soma-total]");
  const number = new Intl.NumberFormat("pt-BR");
  const update = () => { out.textContent = number.format(parts.reduce((sum, input) => sum + (Number(input.value) || 0), 0)); };
  parts.forEach(input => input.addEventListener("input", update)); update();
});

// Review by day: each day's records open in a window on the same page.
document.querySelectorAll("[data-open-dialog]").forEach(button => button.addEventListener("click", () => {
  document.getElementById(button.dataset.openDialog).showModal();
}));
document.querySelectorAll("dialog").forEach(dialog => {
  dialog.querySelectorAll("[data-close-dialog]").forEach(button => button.addEventListener("click", () => dialog.close()));
  // A click on the dimmed area outside the window closes it.
  dialog.addEventListener("click", event => { if (event.target === dialog) dialog.close(); });
});

// Batch validation: "mark all" toggles the pending records of its own form.
document.querySelectorAll("[data-marcar-todos]").forEach(markAll => markAll.addEventListener("change", () =>
  markAll.form.querySelectorAll("[data-lote]").forEach(box => { box.checked = markAll.checked; })));

document.querySelectorAll("[data-auto-submit]").forEach(select => select.addEventListener("change", () => select.form.submit()));

// Importação: a chosen file only fills the text box, which is what gets checked and sent.
const importForm = document.querySelector("[data-importacao]");
if (importForm) {
  const field = importForm.querySelector("[data-arquivo-campo]");
  field.hidden = false;
  field.querySelector("[data-arquivo]").addEventListener("change", event => {
    const file = event.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.addEventListener("load", () => { importForm.querySelector("[data-arquivo-texto]").value = reader.result; });
    reader.readAsText(file, "UTF-8");
  });
}

// Status do Forno: each state cell takes the state's colour, and a range of lines can be filled at once.
const kilnForm = document.querySelector("[data-status-forno]");
if (kilnForm) {
  const paint = select => { select.closest("td").dataset.estado = select.value; };
  const line = (n, part) => kilnForm.elements.namedItem("linhas[" + n + "]." + part);
  kilnForm.querySelectorAll("[data-linha-estado]").forEach(select => select.addEventListener("change", () => paint(select)));
  // An empty line ("V") has no state.
  kilnForm.querySelectorAll("[data-linha-tijolo]").forEach(select => select.addEventListener("change", () => {
    if (select.value !== "") return;
    const state = line(select.name.match(/\d+/)[0], "estado");
    state.value = ""; paint(state);
  }));
  const fill = kilnForm.querySelector("[data-preencher]");
  const note = fill.querySelector("[data-preencher-msg]");
  fill.hidden = false;
  fill.querySelector("[data-aplicar]").addEventListener("click", () => {
    const from = Number(fill.querySelector("[data-de]").value), to = Number(fill.querySelector("[data-ate]").value) || from;
    const brick = fill.querySelector("[data-tijolo]").value, state = brick === "" ? "" : fill.querySelector("[data-estado-lote]").value;
    if (!from) { note.textContent = "Informe a primeira linha."; return; }
    if (brick !== "" && state === "") { note.textContent = "Escolha o status do tijolo."; return; }
    const low = Math.min(from, to), high = Math.max(from, to);
    let count = 0;
    for (let n = low; n <= high; n++) {
      if (!line(n, "idFormato")) continue;
      line(n, "idFormato").value = brick; line(n, "estado").value = state; paint(line(n, "estado")); count++;
    }
    note.textContent = count === 0 ? "Nenhuma linha nesse intervalo." : "Linhas " + low + " a " + high + " preenchidas. Confira no mapa e salve.";
  });

  // Fire: tapping a line number puts the fire there. Heating or burning lines before it are burnt; raw bricks put behind the fire stay raw.
  const fire = kilnForm.querySelector("[data-fogo]");
  const fireNote = fire.querySelector("[data-fogo-msg]"), undoFire = fire.querySelector("[data-fogo-desfazer]");
  const total = kilnForm.querySelectorAll("[data-linha-estado]").length;
  const undoSteps = [];
  const clearChanged = () => kilnForm.querySelectorAll(".kiln-changed").forEach(cell => cell.classList.remove("kiln-changed"));
  const setState = (n, value) => { const state = line(n, "estado"); if (state.value === value) return; state.value = value; paint(state); state.closest("td").classList.add("kiln-changed"); };
  kilnForm.querySelectorAll("[data-fogo-aqui]").forEach(button => button.addEventListener("click", () => {
    const target = Number(button.dataset.fogoAqui);
    fire.hidden = false;
    if (line(target, "idFormato").value === "") { fireNote.textContent = "A linha " + target + " está vazia. Toque em uma linha com tijolo."; return; }
    const before = Array.from({ length: total }, (_, i) => line(i + 1, "estado").value);
    clearChanged();
    for (let n = 1; n < target; n++) if (["ESQUENTE", "QUEIMA"].includes(line(n, "estado").value)) setState(n, "ASSADO");
    setState(target, "QUEIMA");
    for (let n = target + 1; n <= total; n++) if (line(n, "estado").value === "QUEIMA") setState(n, "ESQUENTE");
    undoSteps.push(before); undoFire.hidden = false;
    fireNote.textContent = "Fogo na linha " + target + ". As linhas em esquente antes dela ficaram Assado. Confira no mapa e salve.";
  }));
  undoFire.addEventListener("click", () => {
    const before = undoSteps.pop();
    if (!before) return;
    before.forEach((value, i) => { const state = line(i + 1, "estado"); state.value = value; paint(state); });
    clearChanged();
    undoFire.hidden = undoSteps.length === 0;
    fireNote.textContent = "Voltou como estava antes desse toque.";
  });
  // The quantity follows the brick's reference when the brick changes; an empty line has none.
  const reference = select => (select.selectedOptions[0] && select.selectedOptions[0].dataset.referencia) || "";
  kilnForm.querySelectorAll("[data-linha-tijolo]").forEach(select => select.addEventListener("change", () => {
    const quantity = line(select.name.match(/\d+/)[0], "quantidade");
    if (quantity) quantity.value = select.value === "" ? "" : reference(select);
  }));
  fill.querySelector("[data-aplicar]").addEventListener("click", () => {
    const brick = fill.querySelector("[data-tijolo]");
    const from = Number(fill.querySelector("[data-de]").value), to = Number(fill.querySelector("[data-ate]").value) || from;
    for (let n = Math.min(from, to); n <= Math.max(from, to); n++) {
      const quantity = line(n, "quantidade");
      if (quantity) quantity.value = brick.value === "" ? "" : reference(brick);
    }
  });
}

// Bars drawn with CSS: the width comes from data-largura, because the page cannot carry inline styles.
document.querySelectorAll("[data-largura]").forEach(el => {
  const valor = Math.max(0, Math.min(100, Number(el.dataset.largura) || 0));
  if (el.classList.contains("bar-mark")) el.style.left = valor + "%"; else el.style.width = valor + "%";
});

// Small preferences of each person (sum or average, open tab); the page works the same without them.
const lembrar = (chave, valor) => { try { if (valor === undefined) return localStorage.getItem(chave); localStorage.setItem(chave, valor); } catch (e) { return null; } return null; };

// Fornadas: one load in progress at a time, and the rows per format can be hidden.
(() => {
  const abas = document.querySelectorAll("[data-fornada-tab]");
  if (!abas.length) return;
  const mostrar = id => {
    abas.forEach(a => a.setAttribute("aria-selected", a.dataset.fornadaTab === id ? "true" : "false"));
    document.querySelectorAll("[data-fornada]").forEach(s => { s.hidden = s.dataset.fornada !== id; });
  };
  abas.forEach(a => a.addEventListener("click", () => mostrar(a.dataset.fornadaTab)));
  mostrar(abas[0].dataset.fornadaTab);
})();
document.querySelectorAll("[data-detalhar]").forEach(caixa => caixa.addEventListener("change", () =>
  caixa.closest("[data-fornada]").querySelectorAll("[data-por-formato]").forEach(linha => { linha.hidden = !caixa.checked; })));

// Indicadores: sum or daily average, the four views and the charts (the chart library is loaded only there).
window.addEventListener("load", () => {
  const fonte = document.getElementById("dados-painel");
  if (!fonte) return;
  const d = JSON.parse(fonte.textContent);

  const modos = document.querySelectorAll("[data-modo]");
  const aplicarModo = modo => {
    modos.forEach(b => b.setAttribute("aria-pressed", b.dataset.modo === modo ? "true" : "false"));
    document.querySelectorAll("[data-soma]").forEach(el => { el.textContent = modo === "media" ? el.dataset.media : el.dataset.soma; });
    lembrar("painel-modo", modo);
  };
  modos.forEach(b => b.addEventListener("click", () => aplicarModo(b.dataset.modo)));
  if (lembrar("painel-modo") === "media") aplicarModo("media");

  const desenhados = {};
  const abas = document.querySelectorAll("[data-aba]");
  const abrirAba = nome => {
    abas.forEach(b => b.setAttribute("aria-selected", b.dataset.aba === nome ? "true" : "false"));
    document.querySelectorAll("[data-painel-aba]").forEach(v => { v.hidden = v.dataset.painelAba !== nome; });
    lembrar("painel-aba", nome);
    if (window.Chart && !desenhados[nome] && graficos[nome]) { desenhados[nome] = true; graficos[nome](); }
  };
  abas.forEach(b => b.addEventListener("click", () => abrirAba(b.dataset.aba)));
  document.querySelectorAll("[data-ir-aba]").forEach(b => b.addEventListener("click", () => {
    abrirAba(b.dataset.irAba);
    document.querySelector(".views")?.scrollIntoView({ behavior: "smooth", block: "start" });
  }));

  // Earthy palette (20/11/2026). The keys kept their old names so every chart keeps its meaning:
  // azul = Maromba (moss green), laranja = Enforna (terracotta), verde = 1ª qualidade / pronto (sage), amarelo = 2ª / esquente (gold), vermelho = cru / queima (brick).
  const cor = { azul: "#3F523B", azulClaro: "#A9B79F", laranja: "#C96A32", verde: "#6F8F5F", amarelo: "#D49A3A", vermelho: "#9E4716", grade: "#E6E1D6", texto: "#6B584C", tinta: "#3E2D23" };
  const numero = v => (v ?? 0).toLocaleString("pt-BR", { maximumFractionDigits: 1 });
  const canvas = id => document.getElementById(id);
  const vazio = lista => !lista || !lista.length || lista.every(v => v == null || v === 0);
  const ICONE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/></svg>';
  // An empty chart says what is missing and when it will appear, instead of a blank box.
  const semDados = (id, texto, quando) => {
    const c = canvas(id);
    if (c) c.closest(".dash-canvas").innerHTML = '<div class="dash-empty">' + ICONE + "<strong>" + texto + "</strong>" + (quando ? "<span>" + quando + "</span>" : "") + "</div>";
  };
  // Soft vertical gradient under lines and in bars, in the colour of the series.
  const degrade = (cor1, alfa = .28) => contexto => {
    const { chart } = contexto; const area = chart.chartArea;
    if (!area) return cor1;
    const g = chart.ctx.createLinearGradient(0, area.top, 0, area.bottom);
    g.addColorStop(0, cor1 + Math.round(alfa * 255).toString(16).padStart(2, "0")); g.addColorStop(1, cor1 + "00");
    return g;
  };
  if (window.Chart) {
    Chart.defaults.font.family = '"Inter", "Segoe UI Variable Text", "Segoe UI", sans-serif';
    Chart.defaults.font.size = 12;
    Chart.defaults.color = cor.texto;
    Chart.defaults.animation.duration = 700;
    Object.assign(Chart.defaults.plugins.tooltip, { backgroundColor: cor.tinta, padding: 10, cornerRadius: 8, titleFont: { weight: "700" }, boxPadding: 4, usePointStyle: true });
    Object.assign(Chart.defaults.elements.bar, { borderRadius: 6, borderSkipped: "bottom" });
    Object.assign(Chart.defaults.elements.line, { tension: .3, borderWidth: 3 });
    Object.assign(Chart.defaults.elements.point, { radius: 0, hoverRadius: 5, hitRadius: 10 });
  }
  // The value of each bar written above it, so nobody needs to read the axis (dataset.sufixo adds "%" and such).
  const valores = { id: "valores", afterDatasetsDraw(chart) {
    const visiveis = chart.data.datasets.filter((ds, i) => !chart.getDatasetMeta(i).hidden && ds.type !== "line").length;
    if (chart.data.labels.length * visiveis > 60) return;
    const { ctx } = chart; ctx.save(); ctx.font = "700 11px " + Chart.defaults.font.family; ctx.fillStyle = cor.tinta; ctx.textAlign = "center";
    chart.data.datasets.forEach((ds, i) => {
      const meta = chart.getDatasetMeta(i);
      if (meta.hidden || ds.type === "line" || ds.semValores) return;
      meta.data.forEach((barra, j) => { const v = ds.data[j]; if (v) ctx.fillText(numero(v) + (ds.sufixo || ""), barra.x, barra.y - 6); });
    });
    ctx.restore();
  } };
  // The main number written in the middle of the doughnut.
  const centro = texto => ({ id: "centro", afterDraw(chart) {
    const meta = chart.getDatasetMeta(0); if (!meta.data.length) return;
    const { x, y } = meta.data[0]; const { ctx } = chart; ctx.save(); ctx.textAlign = "center";
    ctx.fillStyle = cor.tinta; ctx.font = "800 26px " + Chart.defaults.font.family; ctx.fillText(texto[0], x, y + 4);
    ctx.fillStyle = cor.texto; ctx.font = "600 11px " + Chart.defaults.font.family; ctx.fillText(texto[1], x, y + 22);
    ctx.restore();
  } });
  const legenda = { position: "bottom", labels: { boxWidth: 9, boxHeight: 9, usePointStyle: true, pointStyle: "rectRounded", padding: 14 } };
  const eixoY = (sufixo, extra = {}) => ({ beginAtZero: true, grid: { color: cor.grade }, border: { display: false }, ticks: { callback: v => numero(v) + sufixo, maxTicksLimit: 6 }, ...extra });
  const eixoX = { grid: { display: false }, border: { display: false }, ticks: { maxRotation: 0, autoSkipPadding: 12 } };
  const opcoes = (sufixo, extra = {}) => ({ responsive: true, maintainAspectRatio: false, layout: { padding: { top: 18 } },
    plugins: { legend: legenda, tooltip: { callbacks: { label: c => " " + c.dataset.label + ": " + numero(c.parsed.y) + sufixo } } },
    scales: { x: eixoX, y: eixoY(sufixo) }, ...extra });
  const barra = { maxBarThickness: 34, categoryPercentage: .72, barPercentage: .9 };
  // Long periods are drawn by week, so the bars stay readable.
  const porSemana = d.dias.length > 31;
  const serie = { rotulos: porSemana ? d.semanas : d.dias, maromba: porSemana ? d.patioMaromba : d.maromba, enforna: porSemana ? d.patioEnforna : d.enforna,
    primeira: porSemana ? d.semanaPrimeira : d.primeiraDia, segunda: porSemana ? d.semanaSegunda : d.segundaDia };
  serie.prontos = serie.primeira.map((v, i) => Math.round(((v || 0) + (serie.segunda[i] || 0)) * 10) / 10);

  // ---- Always visible: small trend in each card and the three main charts ----
  const sparks = { azul: [serie.maromba, cor.azul], laranja: [serie.enforna, cor.laranja], verde: [serie.primeira, cor.verde], amarelo: [serie.segunda, cor.amarelo],
    fornadas: [d.ocupacaoFornadas, "#2F3E2C"] };
  const desenharSparks = () => document.querySelectorAll("[data-spark]").forEach(caixa => {
    const [dados, c] = sparks[caixa.dataset.spark] || [];
    if (!dados) { caixa.hidden = true; return; }
    const semNada = vazio(dados), barras = caixa.dataset.spark === "fornadas" && !semNada;
    const linha = semNada ? [0, 0] : dados;
    new Chart(caixa.querySelector("canvas"), { type: barras ? "bar" : "line",
      data: { labels: linha.map((_, i) => i), datasets: [{ data: linha, borderColor: semNada ? "#D6CFC2" : c, borderDash: semNada ? [4, 4] : [], backgroundColor: barras ? c + "cc" : degrade(c, .35),
        fill: !barras && !semNada, borderWidth: 2, borderRadius: 3, tension: .2, maxBarThickness: 14 }] },
      options: { responsive: true, maintainAspectRatio: false, animation: false, events: [], plugins: { legend: { display: false }, tooltip: { enabled: false } },
        scales: { x: { display: false }, y: { display: false, beginAtZero: true, suggestedMax: semNada ? 1 : undefined } } } });
  });
  const principais = [
    () => {
      if (vazio(serie.maromba) && vazio(serie.enforna) && vazio(serie.prontos))
        return semDados("c-evolucao", "Nenhum lançamento validado no período.", "Os volumes aparecem assim que o Gestor de Produção validar os lançamentos.");
      const ajuda = document.querySelector("[data-evolucao-ajuda]");
      if (ajuda) ajuda.textContent += porSemana ? " Somado por semana." : " Dia a dia, em milheiros.";
      new Chart(canvas("c-evolucao"), { type: "bar", plugins: [valores], data: { labels: serie.rotulos, datasets: [
          { label: "Maromba", data: serie.maromba, backgroundColor: cor.azul, ...barra },
          { label: "Enforna", data: serie.enforna, backgroundColor: cor.laranja, ...barra },
          ...(vazio(serie.prontos) ? [] : [{ type: "line", label: "Saiu pronto (1ª + 2ª)", data: serie.prontos, borderColor: cor.verde, backgroundColor: degrade(cor.verde), fill: true, pointRadius: 3, pointBackgroundColor: "#F9F7F0", pointBorderWidth: 2 }])] },
        options: opcoes(" mil", { interaction: { mode: "index", intersect: false } }) });
    },
    () => {
      const partes = [d.totalPrimeira, d.totalSegunda, d.totalCru];
      if (vazio(partes)) return semDados("c-pizza-qualidade", "Nenhuma Desenforna validada no período.", "A divisão entre 1ª, 2ª e Cru aparece depois da primeira Desenforna validada.");
      const soma = partes.reduce((a, b) => a + b, 0);
      new Chart(canvas("c-pizza-qualidade"), { type: "doughnut", plugins: [centro([Math.round(d.totalPrimeira * 100 / soma) + "%", "de 1ª qualidade"])],
        data: { labels: ["1ª qualidade", "2ª qualidade", "Cru"], datasets: [{ data: partes, backgroundColor: [cor.verde, cor.amarelo, cor.vermelho], borderColor: "#F9F7F0", borderWidth: 3, hoverOffset: 6 }] },
        options: { responsive: true, maintainAspectRatio: false, cutout: "66%", plugins: { legend: legenda,
          tooltip: { callbacks: { label: c => " " + c.label + ": " + numero(c.parsed) + " mil (" + Math.round(c.parsed * 100 / soma) + "%)" } } } } });
    },
    () => {
      if (vazio(d.ocupacaoFornadas)) return semDados("c-ocupacao", "Nenhuma fornada ainda.", "Cada fornada aberta pelo Gestor de Produção vira uma barra.");
      new Chart(canvas("c-ocupacao"), { type: "bar", plugins: [valores], data: { labels: d.fornadasTodas, datasets: [
          { label: "Ocupação do forno", sufixo: "%", data: d.ocupacaoFornadas, backgroundColor: d.ocupacaoFornadas.map(v => v >= 90 ? cor.azul : v >= 60 ? "#6F8A63" : cor.azulClaro), ...barra }] },
        options: opcoes("%", { plugins: { legend: { display: false }, tooltip: { callbacks: { label: c => " " + numero(c.parsed.y) + "% das linhas" } } },
          scales: { x: { ...eixoX, ticks: { autoSkip: false, maxRotation: 0 } }, y: eixoY("%", { max: 100 }) } }) });
    }];

  // ---- Tabs: drawn the first time each one opens ----
  const empilhadoQualidade = (id, rotulos, primeira, segunda, cru) => new Chart(canvas(id), { type: "bar", data: { labels: rotulos, datasets: [
      { label: "1ª qualidade", data: primeira, backgroundColor: cor.verde, borderRadius: 0, maxBarThickness: 26 },
      { label: "2ª qualidade", data: segunda, backgroundColor: cor.amarelo, borderRadius: 0, maxBarThickness: 26 },
      { label: "Cru", data: cru, backgroundColor: cor.vermelho, borderRadius: 0, maxBarThickness: 26 }] },
    options: { indexAxis: "y", responsive: true, maintainAspectRatio: false,
      plugins: { legend: legenda, tooltip: { callbacks: { label: c => " " + c.dataset.label + ": " + numero(c.parsed.x) + "%" } } },
      scales: { x: { stacked: true, max: 100, grid: { color: cor.grade }, border: { display: false }, ticks: { callback: v => v + "%" } }, y: { stacked: true, grid: { display: false }, border: { display: false } } } } });
  const graficos = {
    forno: () => {
      if (vazio(d.horasEsquente) && vazio(d.horasQueima)) semDados("c-horas-fogo", "Nenhuma fornada com os horários do fogo marcados.", "Aparece quando o início do esquente e o fim da queima forem marcados.");
      else new Chart(canvas("c-horas-fogo"), { type: "bar", data: { labels: d.fornadasTodas, datasets: [
          { label: "Esquente", data: d.horasEsquente, backgroundColor: cor.amarelo, borderRadius: 0, maxBarThickness: 34 },
          { label: "Queima", data: d.horasQueima, backgroundColor: cor.vermelho, borderRadius: { topLeft: 6, topRight: 6 }, maxBarThickness: 34 }] },
        options: opcoes(" h", { scales: { x: { ...eixoX, stacked: true }, y: eixoY(" h", { stacked: true }) } }) });
      if (vazio(d.velocidadeFornadas)) return semDados("c-velocidade", "Nenhuma fornada com o início do esquente e o fim da queima marcados.", "A velocidade é calculada pelas linhas da fornada e pelas horas de queima.");
      new Chart(canvas("c-velocidade"), { type: "bar", plugins: [valores], data: { labels: d.fornadasTodas, datasets: [
          { label: "Linhas por 24 h", data: d.velocidadeFornadas, backgroundColor: d.velocidadeFornadas.map(v => v == null ? cor.grade : v >= 13 ? cor.verde : v >= 10 ? cor.amarelo : cor.vermelho), ...barra },
          { type: "line", label: "Normal (" + numero(d.velocidadeReferencia) + ")", data: d.fornadasTodas.map(() => d.velocidadeReferencia), borderColor: cor.texto, borderDash: [6, 6], borderWidth: 2, fill: false }] },
        options: opcoes(" linhas") });
    },
    qualidade: () => {
      if (!d.fornadas.length) {
        semDados("c-tendencia", "Nenhuma fornada com Desenforna ainda.", "Cada fornada com Desenforna validada vira um ponto.");
        semDados("c-qualidade-fornada", "Nenhuma fornada com Desenforna ainda.", "Mostra a divisão de 1ª, 2ª e Cru de cada fornada.");
      } else {
        new Chart(canvas("c-tendencia"), { type: "line", data: { labels: d.fornadas, datasets: [
            { label: "% de 1ª da fornada", data: d.primeira, borderColor: cor.verde, backgroundColor: degrade(cor.verde), fill: true, pointRadius: 5, pointBackgroundColor: "#F9F7F0", pointBorderWidth: 3 },
            { label: "Média das fornadas", data: d.fornadas.map(() => d.qualidadeMedia), borderColor: cor.texto, borderDash: [6, 6], borderWidth: 2, fill: false }] },
          options: opcoes("%", { scales: { x: eixoX, y: eixoY("%", { beginAtZero: false, suggestedMin: 50, max: 100 }) } }) });
        empilhadoQualidade("c-qualidade-fornada", d.fornadas, d.primeira, d.segunda, d.cru);
      }
      if (!d.formatosNomes.length) return semDados("c-formatos", "Nenhuma Desenforna validada no período.");
      empilhadoQualidade("c-formatos", d.formatosNomes, d.formatoPrimeira, d.formatoSegunda, d.formatoCru);
    },
    dia: () => {
      const series = [d.maromba, d.enforna, d.primeiraDia, d.segundaDia];
      if (series.every(vazio)) semDados("c-dia", "Nenhum lançamento validado no período.", "As barras aparecem quando os lançamentos forem validados.");
      else {
        const grafico = new Chart(canvas("c-dia"), { type: "bar", plugins: [valores], data: { labels: d.dias, datasets: [
            { label: "Maromba", data: d.maromba, backgroundColor: cor.azul, ...barra },
            { label: "Enforna", data: d.enforna, backgroundColor: cor.laranja, ...barra },
            { label: "1ª qualidade", data: d.primeiraDia, backgroundColor: cor.verde, ...barra },
            { label: "2ª qualidade", data: d.segundaDia, backgroundColor: cor.amarelo, ...barra }] },
          options: opcoes(" mil", { interaction: { mode: "index", intersect: false } }) });
        document.querySelectorAll("[data-serie]").forEach(botao => botao.addEventListener("click", () => {
          const qual = botao.dataset.serie;
          document.querySelectorAll("[data-serie]").forEach(b => b.setAttribute("aria-pressed", b === botao ? "true" : "false"));
          grafico.data.datasets.forEach((ds, i) => grafico.setDatasetVisibility(i, qual === "todas" || String(i) === qual));
          grafico.update();
        }));
      }
      if (vazio(d.patioMaromba) && vazio(d.patioEnforna)) semDados("c-semanas", "Nenhum lançamento validado no período.");
      else new Chart(canvas("c-semanas"), { type: "bar", plugins: [valores], data: { labels: d.semanas, datasets: [
          { label: "Maromba", data: d.patioMaromba, backgroundColor: cor.azul, ...barra },
          { label: "Enforna", data: d.patioEnforna, backgroundColor: cor.laranja, ...barra }] }, options: opcoes(" mil") });
      const acumular = lista => { let s = 0; return lista.map(v => Math.round((s += v || 0) * 10) / 10); };
      const prontos = d.primeiraDia.map((v, i) => (v || 0) + (d.segundaDia[i] || 0));
      if (vazio(d.maromba) && vazio(d.enforna) && vazio(prontos)) return semDados("c-acumulado", "Nenhum lançamento validado no período.");
      new Chart(canvas("c-acumulado"), { type: "line", data: { labels: d.dias, datasets: [
          { label: "Maromba", data: acumular(d.maromba), borderColor: cor.azul, backgroundColor: degrade(cor.azul, .18), fill: true },
          { label: "Enforna", data: acumular(d.enforna), borderColor: cor.laranja, backgroundColor: degrade(cor.laranja, .14), fill: true },
          { label: "Desenforna (1ª + 2ª)", data: acumular(prontos), borderColor: cor.verde, backgroundColor: degrade(cor.verde, .14), fill: true }] },
        options: opcoes(" mil", { interaction: { mode: "index", intersect: false } }) });
    },
    estoque: () => {
      if (vazio(d.estoquePatio) && vazio(d.estoqueForno)) semDados("c-estoque", "Nenhuma contagem do pátio nem Status do Forno ainda.");
      else new Chart(canvas("c-estoque"), { type: "bar", data: { labels: d.estoqueRotulos, datasets: [
          { label: "Pronto no pátio", data: d.estoquePatio, backgroundColor: cor.azul, borderRadius: 0, maxBarThickness: 26 },
          { label: "Assado no forno", data: d.estoqueForno, backgroundColor: cor.laranja, borderRadius: 0, maxBarThickness: 26 }] },
        options: { indexAxis: "y", responsive: true, maintainAspectRatio: false,
          plugins: { legend: legenda, tooltip: { callbacks: { label: c => " " + c.dataset.label + ": " + numero(c.parsed.x) + " mil" } } },
          scales: { x: { stacked: true, beginAtZero: true, grid: { color: cor.grade }, border: { display: false }, ticks: { callback: v => numero(v) + " mil" } }, y: { stacked: true, grid: { display: false }, border: { display: false } } } } });
      if (vazio(d.entrouFornadas) && vazio(d.saiuFornadas)) return semDados("c-entrou-saiu", "Nenhuma fornada ainda.");
      new Chart(canvas("c-entrou-saiu"), { type: "bar", plugins: [valores], data: { labels: d.fornadasTodas, datasets: [
          { label: "Enforna", data: d.entrouFornadas, backgroundColor: cor.laranja, ...barra },
          { label: "Desenforna", data: d.saiuFornadas, backgroundColor: cor.verde, ...barra }] }, options: opcoes(" mil") });
    }
  };
  if (window.Chart) { desenharSparks(); principais.forEach(desenhar => desenhar()); }
  const salva = lembrar("painel-aba");
  abrirAba(salva && document.querySelector('[data-aba="' + salva + '"]') ? salva : "forno");

  // TV mode: refreshes itself every 5 minutes.
  if (document.body.dataset.tv) setTimeout(() => location.reload(), 5 * 60 * 1000);
});
