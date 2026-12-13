const app = document.querySelector('#app');
const dialog = document.querySelector('#dialog');
const content = document.querySelector('#dialog-body');
const notice = document.querySelector('#notice');
// No celular a agenda abre em lista: o calendário do mês fica pequeno demais para tocar.
const state = {session: {}, view: 'home', work: {}, currentCase: null, mine: localStorage.getItem('erp.mine') === '1',
  agendaMode: matchMedia('(max-width: 760px)').matches ? 'list' : 'calendar'};
const base = new URL('.',import.meta.url).pathname.replace(/\/$/,'');
const route = path => base + path;
const portal = location.pathname.startsWith(route('/portal/'));
const editorial = location.pathname === route('/editorial');
const invite = new URLSearchParams(location.hash.slice(1)).get('convite');
const resetToken = new URLSearchParams(location.hash.slice(1)).get('redefinir');
// Ícones no mesmo padrão da imobiliária: traço fino (1,65), pontas arredondadas, grade 24×24.
const iconPaths = {
  bell: '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/>',
  home: '<path d="m3 10 9-7 9 7v9h-6v-6H9v6H3z"/>',
  search: '<circle cx="10.6" cy="10.6" r="6.1"/><path d="m15.2 15.2 4.3 4.3"/>',
  message: '<path d="M3 11.5a8.8 8.8 0 1 1 4.2 7.6L3 20l1-4.2a8.8 8.8 0 0 1-1-4.3Z"/><path d="M8 11h8m-8 3h5"/>',
  team: '<circle cx="9" cy="7" r="3"/><path d="M3 20v-3a5 5 0 0 1 5-5h2a5 5 0 0 1 5 5v3zm13-16a3 3 0 0 1 0 6m1 3a4 4 0 0 1 4 4v3"/>',
  lock: '<rect x="5" y="10" width="14" height="10" rx="2"/><path d="M8 10V7a4 4 0 1 1 8 0v3m-4 4v2"/>',
  install: '<rect x="6" y="2" width="12" height="20" rx="2"/><path d="M12 7v6m-3-3 3 3 3-3m-4 5h2"/>',
  exit: '<path d="M10 4H4v16h6m-1-8h11m-4-4 4 4-4 4"/>',
  grid: '<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>',
  edit: '<path d="M4 20h4l12-12-4-4L4 16zm10-14 4 4"/>',
  folder: '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/><path d="M3 10h18"/>',
  calendar: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M8 3v4m8-4v4M3 10h18M8 14h2m4 0h2m-8 3h2"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  scale: '<path d="M12 4v16m-5 0h10M5 7h14M12 4l-1 3h2zM5 7l-3 6a3 3 0 0 0 6 0zm14 0-3 6a3 3 0 0 0 6 0z"/>',
  document: '<path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8Z"/><path d="M14 3v5h5M9 13h6m-6 4h4"/>',
  user: '<circle cx="12" cy="8" r="3.5"/><path d="M5 20v-1a6 6 0 0 1 6-6h2a6 6 0 0 1 6 6v1"/>',
  money: '<rect x="3" y="6" width="18" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6.5 9.5v5m11-5v5"/>',
  contract: '<path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8Z"/><path d="M14 3v5h5M8.5 16.5c1-1.5 2-2.5 2.5-1s1 1.5 2 .5 1.5-.5 2.5 0"/>',
  userPlus: '<circle cx="10" cy="8" r="3.5"/><path d="M3 20v-1a6 6 0 0 1 6-6h2c1.2 0 2.3.3 3.2.9M18 14v6m-3-3h6"/>',
  external: '<path d="M14 4h6v6m0-6-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  close: '<path d="m6 6 12 12M18 6 6 18"/>',
  back: '<path d="M15 18l-6-6 6-6"/>',
  next: '<path d="m9 18 6-6-6-6"/>',
  dots: '<circle cx="5" cy="12" r="1.2"/><circle cx="12" cy="12" r="1.2"/><circle cx="19" cy="12" r="1.2"/>',
  enter: '<path d="M20 5v7a3 3 0 0 1-3 3H5m4-4-4 4 4 4"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  eye: '<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z"/><circle cx="12" cy="12" r="3"/>',
  eyeOff: '<path d="M3 3l18 18M10.6 6a9.7 9.7 0 0 1 1.4-.1c6 0 9.5 6.1 9.5 6.1a17 17 0 0 1-2.9 3.6M6.6 6.7C4 8.4 2.5 12 2.5 12S6 18.5 12 18.5c1.8 0 3.3-.5 4.6-1.2M9.9 9.9a3 3 0 0 0 4.2 4.2"/>',
  shield: '<path d="M12 3 5 6v5.5c0 4.3 3 7.8 7 9.5 4-1.7 7-5.2 7-9.5V6z"/><path d="m9 12 2.2 2.2L15.5 10"/>',
  arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>'
};
const icon = (name, size = 20) =>
  `<svg class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${iconPaths[name] || ''}</svg>`;
const ibutton = (name, text, action, cls = '') =>
  `<button type="button" class="${cls}" data-action="${action}" data-id="">${icon(name, 18)}<span>${e(text)}</span></button>`;
const logo = `<span class="lockup"><img src="${route('/mark.png')}" alt="" width="139" height="160"><span>Danilo Carreira<small>Advogados</small></span></span>`;
const areas = ['Criminal', 'Civil', 'Trabalhista', 'Previdenciário', 'Imobiliário', 'Outro'];
const roles = {ADMIN:'Administração', JURIDICO:'Jurídico', FINANCEIRO:'Financeiro', EDITOR:'Editorial', CLIENTE:'Cliente'};
const money = new Intl.NumberFormat('pt-BR', {style:'currency', currency:'BRL'});
const currency = value => money.format(Number(value));
const today = () => new Intl.DateTimeFormat('sv-SE', {timeZone:'America/Sao_Paulo'}).format(new Date());
const stages = ['Novo','Em triagem','Atendido','Consulta agendada','Documentação solicitada','Em análise','Proposta enviada','Em negociação','Contrato fechado','Encerrado'];
const date = value => value ? String(value).slice(0, 10).split('-').reverse().join('/') : '—';
const e = value => String(value ?? '').replace(/[&<>"']/g, char => ({
  '&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;'
}[char]));
const role = (...allowed) => allowed.includes(state.session.role);
const button = (text, action, id = '', cls = 'secondary small-button') =>
  `<button type="button" class="${cls}" data-action="${action}" data-id="${id}">${e(text)}</button>`;
const tag = (text, style = '') => `<span class="tag ${style}">${e(text)}</span>`;
const titled = (title, text, action = '', crumb = '') => `<div class="page-title"><div>${crumb}<h1>${e(title)}</h1>
  ${text ? `<p>${e(text)}</p>` : ''}</div><div class="actions">${action}</div></div>`;
const empty = text => `<p class="empty">${e(text)}</p>`;
const panel = (title, html, action = '', count = '') => `<section class="panel"><div class="section-head">
  <h2>${e(title)}${count !== '' ? ` <span class="count">${e(count)}</span>` : ''}</h2>${action ? `<div class="actions">${action}</div>` : ''}</div>${html}</section>`;
// Coluna terminada em ':num' alinha à direita com numerais tabulares (valores, horas).
const table = (columns, rows, message = 'Nenhum registro encontrado.') => {
  if (!rows.length) return empty(message);
  const cols = columns.map(c => { const [label, kind] = String(c ?? '').split(':'); return {label, cls:kind === 'num' ? ' class="num"' : ''}; });
  return `<div class="table-wrap"><table><thead><tr>${cols.map(c => `<th scope="col"${c.cls}>${c.label ? e(c.label) : '<span class="sr-only">Ações</span>'}</th>`).join('')}</tr></thead>
     <tbody>${rows.map(row => `<tr>${row.map((cell,i) => `<td data-label="${e(cols[i]?.label || '')}"${cols[i]?.cls || ''}>${cell}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
};
const rowActions = (...items) => {
  const list = items.filter(Boolean);
  if (list.length <= 1) return `<div class="actions">${list.join('')}</div>`;
  return `<div class="actions">${list[0]}<details class="menu"><summary class="button secondary small-button" aria-label="Mais ações">${icon('dots',16)}</summary>
    <div class="menu-pop">${list.slice(1).join('')}</div></details></div>`;
};
const detail = (main, info) => `<strong>${e(main)}</strong><div class="meta">${e(info)}</div>`;
// Campo da faixa-etiqueta. Com destino, vira atalho para o módulo.
const count = new Intl.NumberFormat('pt-BR');
// Ícone do assunto do indicador: ajuda a achar o número certo sem ler o rótulo inteiro.
const metricIcons = {agenda:'calendar', notices:'scale', cases:'folder', finance:'money', clients:'user', hours:'clock'};
const metric = (label, raw, target = '', tone = '') => (value => {
  const glyph = metricIcons[target] ? `<i class="ledger-icon" aria-hidden="true">${icon(metricIcons[target],16)}</i>` : '';
  return target
    ? `<button type="button" class="ledger-cell ${tone}" data-action="nav" data-id="${target}"><span>${glyph}${e(label)}</span><strong>${e(value)}</strong></button>`
    : `<div class="ledger-cell ${tone}"><span>${e(label)}</span><strong>${e(value)}</strong></div>`;
})(typeof raw === 'number' ? count.format(raw) : raw ?? '—');
// Data relativa ("hoje", "amanhã", "há 3 dias") para quem lê prazo, não calendário.
const weekday = new Intl.DateTimeFormat('pt-BR',{weekday:'short',timeZone:'UTC'});
const daysFrom = value => Math.round((Date.parse(String(value).slice(0,10)) - Date.parse(today())) / 864e5);
const relative = value => {
  if (!value) return '';
  const d = daysFrom(value);
  if (d === 0) return 'hoje';
  if (d === 1) return 'amanhã';
  if (d === -1) return 'ontem';
  if (d < 0) return `há ${-d} dias`;
  if (d < 7) return weekday.format(new Date(String(value).slice(0,10) + 'T12:00:00Z')).replace('.','');
  return `em ${d} dias`;
};
const when = value => `${date(value)}${value ? `<div class="meta">${relative(value)}</div>` : ''}`;
const download = id => `<a class="button secondary small-button" href="${route('/api/documents/')}${id}/download">Baixar</a>`;
const dueStatus = invoice => {
  if (Number(invoice.paid) >= Number(invoice.amount)) return tag('Quitada', 'good');
  if (invoice.due_on < today()) return tag('Vencida', 'bad');
  return Number(invoice.paid) > 0 ? tag('Parcial', 'warn') : tag('A vencer');
};

let inFlight = 0;
const busy = delta => {
  inFlight = Math.max(0, inFlight + delta);
  document.documentElement.toggleAttribute('data-busy', inFlight > 0);
};
async function api(path, options = {}) {
  const headers = new Headers(options.headers);
  if (options.method && options.method !== 'GET') headers.set('X-XSRF-TOKEN', state.session.csrf);
  if (options.body && typeof options.body === 'string') headers.set('Content-Type', 'application/json');
  let response;
  const quiet = path.endsWith('/summary');
  if (!quiet) busy(1);
  try {
    response = await fetch(route(path), {...options, headers, cache:'no-store'});
  } catch {
    // "Failed to fetch" cru, em inglês, derrubava a tela (auditoria C-05).
    throw new Error('Não foi possível conectar ao servidor. Verifique a internet e tente de novo.');
  } finally {
    if (!quiet) busy(-1);
  }
  if (response.status >= 500 && response.status !== 502 && response.status !== 503) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.message || 'O servidor encontrou um problema. Tente de novo em instantes.');
  }
  // Diferença entre o relógio do servidor e o do computador (o cronômetro usa a hora do servidor).
  const serverDate = Date.parse(response.headers.get('Date') || '');
  if (!Number.isNaN(serverDate)) state.clockSkew = serverDate + 500 - Date.now();
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    if (response.status === 409) {
      const conflict = new Error(error.message || 'Registro alterado. Atualize a tela.');
      conflict.conflict = true;
      throw conflict;
    }
    throw new Error(error.message || (response.status === 401 ? 'Confira o e-mail e a senha.' :
      response.status === 403 ? 'Acesso restrito. Entre novamente se sua sessão expirou.' : 'Não foi possível concluir.'));
  }
  const text = await response.text();
  return text ? JSON.parse(text) : undefined;
}
const post = (path, data, method = 'POST') => api(path, {method, body:JSON.stringify(data)});
let noticeTimer;
function notify(message, action) {
  state.notified = true;
  notice.innerHTML = e(message) + (action ? ` <button type="button" class="notice-action" data-action="${e(action.name)}" data-id="${e(action.id)}">${e(action.label)}</button>` : '');
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => notice.textContent = '', action ? 12000 : 6500);
}

function input(name, label, opts = {}) {
  return `<label>${e(label)}<input name="${name}" type="${opts.type || 'text'}" value="${e(opts.value)}"
    ${opts.optional ? '' : 'required'} ${opts.extra || ''}></label>`;
}
function select(name, label, values, selected, prompt = 'Selecione') {
  return `<label>${e(label)}<select name="${name}" required>
    <option value="">${e(prompt)}</option>${values.map(item => {
      const [value, text] = Array.isArray(item) ? item : [item, item];
      return `<option value="${e(value)}" ${String(value) === String(selected) ? 'selected' : ''}>${e(text)}</option>`;
    }).join('')}
    </select></label>`;
}
const textarea = (name, label, value = '', required = false) =>
  `<label>${e(label)}<textarea name="${name}" ${required ? 'required' : ''}>${e(value)}</textarea></label>`;
const checkbox = (name, label, checked = false) =>
  `<label class="check"><input name="${name}" type="checkbox" ${checked ? 'checked' : ''}> ${e(label)}</label>`;
const dateInput = (name, text, value = '') => input(name, text, {type:'date', value});
const amountField = (name, label) => input(name, label, {type:'number', extra:'min="0.01" step="0.01"'});
const clientOptions = () => state.options.clients.map(c => [c.id, c.name]);
const caseOptions = () => state.options.cases.map(c => [c.id, c.title + (c.cnj ? ' · ' + c.cnj : '')]);

function modal(title, html) {
  cancelSoftClose(dialog);
  document.querySelector('#dialog-title').textContent = title;
  content.innerHTML = html;
  dialog.classList.toggle('wide', content.querySelectorAll('form label').length > 7);
  for (const field of content.querySelectorAll('select')) {
    if (field.options.length < 30) continue;
    const choices = Array.from(field.options);
    const search = document.createElement('input');
    search.type = 'search';
    search.placeholder = 'Digite para filtrar as opções';
    search.setAttribute('aria-label','Filtrar opções de ' + field.parentElement.textContent.split(choices[0].text)[0].trim());
    const normalize = text => text.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();
    search.oninput = () => {
      const value = field.value;
      const term = normalize(search.value.trim());
      field.replaceChildren(...choices.filter(o => !o.value || o.value === value || normalize(o.text).includes(term)));
      field.value = value;
    };
    field.parentElement.before(search);
  }
  if (!dialog.open) dialog.showModal();
  // Foco no primeiro campo (antes ia para o "Fechar" e o Enter fechava o formulário).
  const first = content.querySelector('input:not([type=hidden]):not([disabled]), select, textarea');
  if (first) first.focus();
}
// Fechamento suave: a janela desce/some antes de fechar. Se outra janela abrir no meio, a saída é cancelada.
const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)');
function softClose(d) {
  const close = HTMLDialogElement.prototype.close.bind(d);
  d.close = value => {
    if (!d.open || reduceMotion.matches) return close(value);
    if (d.closeTimer) return;
    d.dataset.closing = '';
    d.closeTimer = setTimeout(() => { d.closeTimer = null; delete d.dataset.closing; close(value); }, 160);
  };
  d.addEventListener('cancel', event => { event.preventDefault(); d.close(); });
}
function cancelSoftClose(d) {
  if (!d.closeTimer) return;
  clearTimeout(d.closeTimer); d.closeTimer = null; delete d.dataset.closing;
}
softClose(dialog);
document.querySelector('#close-dialog').onclick = () => dialog.close();

function bindForm(form, callback) {
  // A mensagem de erro some assim que a pessoa começa a corrigir o campo.
  form.addEventListener('input', () => { const error = form.querySelector('.form-error'); if (error?.textContent) error.textContent = ''; });
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const submit = form.querySelector('[type=submit]');
    const error = form.querySelector('.form-error');
    submit.disabled = true;
    error.textContent = '';
    try {
      await callback(new FormData(form));
    } catch (problem) {
      error.textContent = problem.message;
      if (problem.conflict && dialog.open) {
        error.insertAdjacentHTML('beforeend',button('Descartar rascunho e atualizar','conflict-refresh'));
      }
      // Em formulários longos o erro fica fora da área visível; traz para perto do botão.
      error.scrollIntoView({block:'nearest'});
    } finally {
      submit.disabled = false;
    }
  });
}

const destructive = /^(Remover|Revogar|Estornar|Excluir|Cancelar cobrança|Suspender|Desativar|Descartar|Redefinir)/;
// Convite pelo WhatsApp do próprio aparelho, quando o cliente tem celular cadastrado.
function inviteWhatsapp(clientId, url) {
  const client = (state.work.clients || []).find(c => c.id === clientId);
  let phone = String(client?.phone || '').replace(/\D/g,'');
  if (phone.length < 10) return '';
  if (phone.length <= 11) phone = '55' + phone;
  const text = `Olá, ${String(client.name).split(' ')[0]}! Este é o seu acesso ao portal do escritório, onde você acompanha o processo e os pagamentos: ${url} (o link vale por 48 horas).`;
  return `<a class="button secondary" href="https://wa.me/${phone}?text=${encodeURIComponent(text)}" target="_blank" rel="noopener noreferrer">Enviar pelo WhatsApp</a>`;
}
function formDialog(title, fields, callback, submit = 'Salvar', after) {
  // Ação destrutiva em vermelho e sempre com uma saída explícita (auditoria C-09).
  const danger = destructive.test(submit);
  modal(title, `<form class="form-grid">${fields}<p class="form-error" role="alert"></p>
    <div class="actions"><button type="button" class="secondary" data-close>${submit.startsWith('Cancelar') ? 'Voltar' : 'Cancelar'}</button>
      <button type="submit" class="${danger ? 'danger' : ''}">${e(submit)}</button></div></form>`);
  content.querySelector('[data-close]').onclick = () => dialog.close();
  if (!content.querySelector('input:not([type=hidden]), select, textarea')) {
    content.querySelector(danger ? '[data-close]' : '[type=submit]').focus();
  }
  bindForm(content.querySelector('form'), async data => {
    state.notified = false;
    await callback(data, Object.fromEntries(data));
    dialog.close();
    if (!state.notified) notify('Alterações salvas.');
    await refresh();
    if (after) await after();
  });
}

async function init() {
  try {
    state.session = await api('/api/session');
    if (resetToken) return resetPassword();
    if (!state.session.role || (invite && portal)) return login();
    if (!portal && role('CLIENTE')) return location.assign(route('/portal/'));
    if (!editorial && role('EDITOR')) return location.assign(route('/editorial'));
    await refresh();
  } catch (error) {
    // Com a tela já carregada, mantém os dados e só avisa; na primeira carga, oferece tentar de novo.
    if (state.work || state.notices) {
      notify(error.message);
      return;
    }
    app.innerHTML = `<div class="loading" role="alert"><p>${e(error.message)}</p>
      <div class="actions"><button type="button" id="retry">Tentar novamente</button><a href="${route('/')}">Voltar à entrada</a></div></div>`;
    document.querySelector('#retry').onclick = () => {
      app.innerHTML = '<p class="loading">Carregando…</p>';
      init();
    };
  }
}

// Painel de marca da entrada: promessa do produto em uma frase e o que ele resolve, sobre o nanquim do escritório.
const authCopy = {
  erp: {title:'O escritório inteiro, em um só lugar.', items:[['calendar','Prazos do DJEN calculados e lançados na agenda'],
    ['user','Clientes acompanham o processo pelo portal'],['money','Honorários, cobranças e horas sem planilha']]},
  portal: {title:'Seu processo, sem precisar ligar.', items:[['folder','Veja as novidades do seu processo'],
    ['money','Boletos e Pix das parcelas em um clique'],['message','Fale com o escritório por aqui']]},
  editorial: {title:'Conteúdo do site, publicado com calma.', items:[['edit','Escreva e revise artigos'],
    ['document','Rascunho fica oculto até publicar'],['external','Atualize o site institucional']]}
};
function authBrand(title, text) {
  const copy = authCopy[portal ? 'portal' : editorial ? 'editorial' : 'erp'];
  return `<section class="auth-brand"><img class="auth-watermark" src="${route('/mark.png')}" alt="" aria-hidden="true">
    ${logo}
    <div class="auth-pitch"><span class="auth-kicker">${e(title)}</span><h1>${e(copy.title)}</h1>
      <ul class="auth-points">${copy.items.map(([glyph, label]) => `<li><i aria-hidden="true">${icon(glyph,18)}</i>${e(label)}</li>`).join('')}</ul></div>
    <div class="auth-foot"><span>${icon('shield',16)}Conexão segura · seus dados ficam com o escritório</span><span>Botucatu · SP</span></div></section>`;
}

// Mostrar/ocultar senha e aviso de Caps Lock: os dois erros mais comuns na entrada.
function passwordHelpers(root) {
  root.querySelectorAll('input[type=password]').forEach(field => {
    const wrap = document.createElement('span');
    wrap.className = 'password-field';
    field.replaceWith(wrap);
    wrap.append(field);
    wrap.insertAdjacentHTML('beforeend',`<button type="button" class="pw-toggle" aria-label="Mostrar senha" aria-pressed="false">${icon('eye',18)}</button>`);
    const toggle = wrap.querySelector('.pw-toggle');
    toggle.addEventListener('click', () => {
      const show = field.type === 'password';
      field.type = show ? 'text' : 'password';
      toggle.setAttribute('aria-pressed', String(show));
      toggle.setAttribute('aria-label', show ? 'Ocultar senha' : 'Mostrar senha');
      toggle.innerHTML = icon(show ? 'eyeOff' : 'eye',18);
      field.focus();
    });
    const caps = document.createElement('span');
    caps.className = 'caps-hint'; caps.hidden = true; caps.textContent = 'Caps Lock está ligado.';
    wrap.after(caps);
    const check = event => { if (event.getModifierState) caps.hidden = !event.getModifierState('CapsLock'); };
    field.addEventListener('keyup', check); field.addEventListener('keydown', check);
  });
}

function login(prefill = '', activate = Boolean(invite)) {
  const activation = portal && activate && invite;
  const entry = portal ? 'Área do cliente' : editorial ? 'Painel editorial' : 'Gestão do escritório';
  app.innerHTML = `<main class="auth">${authBrand(entry, portal ? 'Processos, documentos e pagamentos em um só lugar.' :
      editorial ? 'Artigos e conteúdo institucional do site.' : 'Prazos, processos, clientes e financeiro do escritório.')}
    <section class="auth-main"><div class="auth-form"><div class="auth-head"><h2>${activation ? 'Ative seu acesso' : 'Bem-vindo de volta'}</h2>
    <p class="muted">${activation ? 'Falta só criar sua senha.' : portal ? 'Entre com o e-mail cadastrado no escritório.' : 'Entre para ver os prazos e o trabalho de hoje.'}</p></div>
    <form>${activation ? '<p class="muted">Crie uma senha com pelo menos 12 caracteres.</p>' :
      input('username',portal ? 'E-mail' : 'Usuário ou e-mail',
        {type:portal ? 'email' : 'text',value:prefill,extra:'autocomplete="username" autocapitalize="none"'})}
    ${input('password','Senha',{type:'password',extra:activation ? 'minlength="12" autocomplete="new-password"' : 'autocomplete="current-password"'})}
    <p class="form-error" role="alert"></p><button class="gold" type="submit">${activation ? 'Ativar acesso' : 'Entrar'}${icon('arrow',18)}</button></form>
    <div class="switch"><span class="meta">${portal ? 'Faz parte da equipe?' : 'É cliente do escritório?'}</span>
    <a class="nav-link" href="${route(portal ? '/' : '/portal/')}">${portal ? 'Acesso da equipe' : 'Área do cliente'}</a></div></div></section></main>`;
  bindForm(app.querySelector('form'), async data => {
    if (activation) {
      const result = await post('/api/activate', {token:invite, password:data.get('password')});
      history.replaceState(null, '', route('/portal/'));
      login(result.email, false);
      notify('Acesso ativado. Entre com sua nova senha.');
      return;
    }
    const response = await fetch(route('/login'), {method:'POST',
      headers:{'X-XSRF-TOKEN':state.session.csrf}, body:new URLSearchParams(data)});
    if (!response.ok) {
      const problem = await response.json().catch(() => ({}));
      if (problem.twoFactor && !app.querySelector('[name=code]')) {
        app.querySelector('[name=password]').closest('label').insertAdjacentHTML('afterend',
          input('code','Código do aplicativo autenticador',{extra:'inputmode="numeric" autocomplete="one-time-code" maxlength="6" pattern="[0-9]{6}"'}));
        app.querySelector('[name=code]').focus();
      }
      throw new Error(problem.message || 'Confira o e-mail e a senha.');
    }
    location.reload();
  });
  if (!activation) {
    app.querySelector('.auth-form form').insertAdjacentHTML('beforeend','<button type="button" class="link-button" data-action="forgot">Esqueci minha senha</button>');
  }
  passwordHelpers(app.querySelector('.auth-form'));
}

function forgotPassword() {
  modal('Recuperar senha',`<form class="form-grid"><p class="muted">Informe o e-mail da sua conta. Enviaremos um link para você criar uma nova senha.</p>
    ${input('email','E-mail',{type:'email',extra:'autocomplete="email"'})}<p class="form-error" role="alert"></p>
    <div class="actions"><button type="submit">Enviar link</button></div></form>`);
  bindForm(content.querySelector('form'), async data => {
    const result = await post('/api/public/senha/esqueci',{email:data.get('email')});
    dialog.close();
    notify(result.message);
  });
}

function resetPassword() {
  app.innerHTML = `<main class="auth">${authBrand('Nova senha','O link vale por 1 hora e só pode ser usado uma vez.')}
    <section class="auth-main"><div class="auth-form"><h2>Crie sua nova senha</h2><form>
    <p class="muted">Use pelo menos 12 caracteres. Uma frase fácil de lembrar funciona bem.</p>
    ${input('password','Nova senha',{type:'password',extra:'minlength="12" autocomplete="new-password"'})}
    ${input('confirm','Repita a nova senha',{type:'password',extra:'minlength="12" autocomplete="new-password"'})}
    <p class="form-error" role="alert"></p><button class="gold" type="submit">Salvar nova senha</button></form></div></section></main>`;
  passwordHelpers(app.querySelector('.auth-form'));
  bindForm(app.querySelector('form'), async data => {
    if (data.get('password') !== data.get('confirm')) throw new Error('As senhas não são iguais.');
    const result = await post('/api/public/senha/redefinir',{token:resetToken,password:data.get('password')});
    const target = result.role === 'CLIENTE' ? '/portal/' : '/';
    history.replaceState(null,'',route(target));
    if (result.role === 'CLIENTE' && !portal) return location.assign(route('/portal/'));
    login(result.email,false);
    notify('Senha alterada. Entre com a nova senha.');
  });
}

async function accountDialog() {
  const me = await api('/api/conta');
  const staff = me.role !== 'CLIENTE';
  modal('Minha conta',`<div class="details"><dl class="facts"><dt>Nome</dt><dd>${e(me.name)}</dd><dt>E-mail</dt><dd>${e(me.email)}</dd>
      <dt>Perfil</dt><dd>${e(roles[me.role])}</dd></dl>
    ${staff ? `<label class="check"><input type="checkbox" data-notify ${me.notify_email ? 'checked' : ''}>
      Receber por e-mail o resumo diário e os avisos de intimações</label>` : ''}
    <h3>Verificação em duas etapas</h3>
    <p class="muted">Além da senha, o acesso pede um código de 6 dígitos do celular (Google Authenticator, Microsoft Authenticator ou Authy).
      Recomendado para toda a equipe.</p>
    <div class="actions">${me.totp_enabled ? tag('Ativada','good') + button('Desativar','totp-off') : tag('Desativada') + button('Ativar','totp-on','','')}</div>
    <h3>Senha</h3><div class="actions">${button('Trocar senha','password-change')}</div></div>`);
  content.querySelector('[data-notify]')?.addEventListener('change', async event => {
    await post('/api/conta/avisos',{notifyEmail:event.target.checked},'PUT');
    notify(event.target.checked ? 'Avisos por e-mail ligados.' : 'Avisos por e-mail desligados.');
  });
}

const pagedLists = {cases:'cases',clients:'clients',finance:'invoices',contracts:'contracts',agenda:'tasks'};
function listKey() {
  return state.view === 'agenda' && state.agendaMode !== 'list' ? null : pagedLists[state.view];
}
async function loadWork() {
  const params = new URLSearchParams({view:state.view});
  if (state.mine) params.set('mine','true');
  const key = listKey();
  if (key) {
    params.set('page',state.listPage || 1);
    for (const [name,value] of Object.entries(state.filters || {})) if (value) params.set(name,value);
  } else if (state.view === 'agenda') {
    const first = new Date((state.agendaMonth || today().slice(0,7)) + '-01T00:00:00Z');
    first.setUTCDate(1 - (first.getUTCDay()+6)%7);
    params.set('start',first.toISOString().slice(0,10));
  }
  return api('/api/work?' + params);
}
function listTools() {
  const key = listKey();
  if (!key) return '';
  const labels = {cases:'Processo, CNJ ou cliente',clients:'Nome, documento, e-mail ou telefone',
    invoices:'Cliente ou honorários',contracts:'Contrato ou cliente',tasks:'Compromisso, processo ou CNJ'};
  const f = state.filters || {};
  const page = state.listPage || 1;
  return `<form id="list-filter" class="list-filter">
    <label>${labels[key]}<input type="search" maxlength="150" name="q" value="${e(f.q || '')}"></label>
    ${key === 'invoices' ? input('due','Vencimento até',{type:'date',optional:true,value:f.due || ''}) : ''}
    ${['invoices','tasks'].includes(key) ? checkbox('pending','Só pendentes',f.pending) : ''}
    <button type="submit">Filtrar</button>${button('Limpar','list-clear','','secondary')}
    </form><div class="actions">${page > 1 ? button('Anterior','list-page',page-1) : ''}
    <span class="meta">Página ${page} · ${state.work[key].length} registro(s)</span>
    ${state.work.hasNext ? button('Próxima','list-page',page+1) : ''}</div>`;
}
document.addEventListener('submit', async event => {
  if (event.target.id !== 'list-filter') return;
  event.preventDefault();
  const data = new FormData(event.target);
  state.filters = {q:data.get('q'),due:data.get('due'),pending:data.has('pending')};
  state.listPage = 1;
  try { await refresh(); } catch (error) { notify(error.message); }
});

let workRequest = 0;
let lastView;
async function refresh() {
  if (portal) {
    if (!role('CLIENTE')) {
      app.innerHTML = `<main class="portal"><header>${logo}${button('Sair','logout')}</header>
        <div class="content">${titled('Área do cliente','Entre com uma conta ativada por convite para acessar o portal.')}
        <a href="${route('/')}" >Voltar ao escritório</a></div></main>`;
      return;
    }
    renderPortal(await api('/api/portal'));
    return;
  }
  if (editorial) {
    const [articles, siteContent] = await Promise.all([api('/api/editorial/articles'),api('/api/public/site')]);
    state.siteContent = siteContent;
    renderEditorial(articles);
    return;
  }
  const request = ++workRequest;
  const view = state.view;
  const work = await loadWork();
  if (request !== workRequest) return;
  const updates = {work};
  updates.integrations = state.integrations ?? await api('/api/integracoes').catch(() => ({}));
  if (request !== workRequest) return;
  if (view === 'case') {
    const id = state.currentCase.case.id;
    updates.currentCase = await api('/api/cases/' + id);
    updates.caseSignatures = await api('/api/assinaturas?caseId=' + id).catch(() => []);
  }
  if (view === 'notices') updates.notices = await api('/api/intimacoes?pagina=' + (state.noticePage || 1));
  if (view === 'templates') updates.templates = await api('/api/modelos');
  if (view === 'team' && role('ADMIN')) updates.whatsappLog = await api('/api/whatsapp/mensagens').catch(() => null);
  if (view === 'hours') updates.hours = await api('/api/horas?' + new URLSearchParams(state.hoursPeriod || {}));
  if (request !== workRequest) return;
  Object.assign(state,updates);
  renderWork();
  if (!state.autoSynced && role('ADMIN','JURIDICO')) {
    state.autoSynced = true;
    syncNotices(true).catch(() => {});
  }
}

// Robô de intimações: o navegador consulta o DJEN (API pública do CNJ, só atende IPs do Brasil)
// e entrega as comunicações ao ERP, que grava sem duplicar e vincula aos processos pelo número CNJ.
const DJEN = 'https://comunicaapi.pje.jus.br/api/v1/comunicacao';
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
async function djenFetch(monitor, deliver) {
  const start = Date.parse(String(monitor.sync_from).slice(0,10));
  const end = Date.parse(String(monitor.sync_until).slice(0,10));
  const day = 86400000;
  if (end - start > 30 * day) {
    for (let cursor = start; cursor <= end; cursor += 31 * day) {
      await djenFetch({...monitor, sync_from:new Date(cursor).toISOString().slice(0,10),
        sync_until:new Date(Math.min(end, cursor + 30 * day)).toISOString().slice(0,10)}, deliver);
    }
    return;
  }
  const seen = new Set();
  let expected;
  const incomplete = () => new Error('Busca incompleta no DJEN. Confira as publicações e repita a busca.');
  const items = [];
  for (let page = 1; page <= 30; page++) {
    const query = new URLSearchParams({numeroOab:monitor.oab_number, ufOab:monitor.oab_uf,
      dataDisponibilizacaoInicio:String(monitor.sync_from).slice(0,10), dataDisponibilizacaoFim:String(monitor.sync_until).slice(0,10),
      itensPorPagina:100, pagina:page});
    let response;
    try {
      response = await fetch(DJEN + '?' + query, {cache:'no-store', credentials:'omit', referrerPolicy:'no-referrer'});
    } catch {
      throw new Error('Não foi possível acessar o DJEN. Confira a internet.');
    }
    if (response.status === 429) throw new Error('Limite de consultas do DJEN atingido. Tente de novo em um minuto.');
    if (!response.ok) throw new Error('O DJEN respondeu com erro ' + response.status + '.');
    const body = await response.json();
    if (!Array.isArray(body?.items) || !/^[0-9]{1,9}$/.test(String(body.count))) throw incomplete();
    const count = Number(body.count);
    if (expected !== undefined && count !== expected) throw incomplete();
    expected = count;
    if (count > 3000) {
      const from = Date.parse(String(monitor.sync_from).slice(0,10));
      const until = Date.parse(String(monitor.sync_until).slice(0,10));
      if (!(from < until)) throw incomplete();
      const mid = from + Math.floor((until - from) / 172800000) * 86400000;
      await djenFetch({...monitor, sync_until:new Date(mid).toISOString().slice(0,10)}, deliver);
      return djenFetch({...monitor, sync_from:new Date(mid + 86400000).toISOString().slice(0,10)}, deliver);
    }
    for (const item of body.items) {
      const id = Number(item?.id);
      if (!Number.isSafeInteger(id) || id <= 0 || seen.has(id)) throw incomplete();
      seen.add(id);
      items.push(item);
    }
    if (items.length === count) return deliver(items, String(monitor.sync_until).slice(0,10));
    if (!body.items.length || items.length > count) throw incomplete();
    await wait(1200);
  }
  throw incomplete();
}
async function syncNotices(silent = false) {
  const data = await api('/api/intimacoes');
  const stale = monitor => !silent || monitor.last_error || !monitor.last_sync_at || Date.now() - new Date(monitor.last_sync_at) > 3 * 3600e3;
  const monitors = data.monitors.filter(monitor => monitor.active && stale(monitor));
  if (!monitors.length) {
    if (!silent) notify(data.monitors.length ? 'Nenhuma OAB ativa para buscar.' : 'Cadastre uma OAB para monitorar.');
    return;
  }
  let imported = 0, linked = 0;
  const errors = [];
  for (const monitor of monitors) {
    try {
      await djenFetch(monitor, async (items, until) => {
        const result = await post(`/api/intimacoes/monitores/${monitor.id}/importacao`, {items, until});
        imported += result.imported;
        linked += result.linked;
      });
    } catch (error) {
      errors.push(`OAB ${monitor.oab_number}/${monitor.oab_uf}: ${error.message}`);
      await post(`/api/intimacoes/monitores/${monitor.id}/falha`,{error:error.message},'PUT').catch(() => {});
    }
  }
  if (imported || errors.length || !silent) {
    const text = imported
      ? `${imported} nova${imported > 1 ? 's' : ''} intimaç${imported > 1 ? 'ões' : 'ão'} no DJEN` + (linked ? `, ${linked} vinculada${linked > 1 ? 's' : ''} a processos.` : '.')
      : errors.length ? 'A busca no DJEN ficou incompleta.' : 'Nenhuma intimação nova no DJEN.';
    if (!dialog.open) await refresh();
    // Aviso curto; o detalhe de cada OAB fica no quadro "Integrações com problema".
    notify(errors.length ? `${text} ${errors.length === 1 ? '1 OAB não respondeu' : errors.length + ' OABs não responderam'}; tentaremos de novo.` : text);
  }
}

// [chave, rótulo, ícone, perfis, rótulo curto (celular), grupo]. A ordem é a do uso diário.
const navs = [
  ['home','Visão geral','home','ADMIN JURIDICO FINANCEIRO','Início','Trabalho'],
  ['agenda','Prazos e agenda','calendar','ADMIN JURIDICO','Agenda','Trabalho'],
  ['notices','Intimações','scale','ADMIN JURIDICO','Intimações','Trabalho'],
  ['cases','Processos','folder','ADMIN JURIDICO','Processos','Trabalho'],
  ['hours','Controle de horas','clock','ADMIN JURIDICO FINANCEIRO','Horas','Trabalho'],
  ['clients','Clientes','user','ADMIN JURIDICO FINANCEIRO','Clientes','Pessoas'],
  ['leads','Interessados','userPlus','ADMIN JURIDICO','Interessados','Pessoas'],
  ['support','Atendimentos do portal','message','ADMIN JURIDICO','Atendimentos','Pessoas'],
  ['finance','Financeiro','money','ADMIN FINANCEIRO','Financeiro','Financeiro'],
  ['contracts','Contratos','contract','ADMIN FINANCEIRO','Contratos','Financeiro'],
  ['templates','Modelos','document','ADMIN JURIDICO','Modelos','Escritório'],
  ['team','Equipe e acessos','team','ADMIN','Equipe','Escritório']
];

function renderWork() {
  closeSheets();
  const view = state.view;
  const active = view === 'case' ? 'cases' : view;
  const initials = state.session.name.split(/\s+/).slice(0,2).map(p => p[0]).join('').toUpperCase();
  const pendingNotices = Number(state.work.pending_notices || 0);
  const groups = [...new Set(allowedNavs().map(n => n[5]))];
  app.innerHTML = `<div class="layout"><aside class="sidebar">${logo}
    <nav aria-label="Módulos">${groups.map(group => `<div class="nav-group"><span>${e(group)}</span>
      ${allowedNavs().filter(n => n[5] === group).map(([key,label,glyph]) =>
      `<button type="button" data-action="nav" data-id="${key}" ${active === key ? 'aria-current="page"' : ''}>
      <span class="side-icon">${icon(glyph,18)}</span>${label}${key === 'notices' && pendingNotices ?
        `<span class="nav-count" aria-label="${pendingNotices} a analisar">${pendingNotices > 99 ? '99+' : pendingNotices}</span>` : ''}</button>`).join('')}</div>`).join('')}</nav>
    <div class="sidebar-footer">${role('ADMIN') ? `<a class="button" href="${route('/editorial')}"><span class="side-icon">${icon('edit',18)}</span><span>Painel editorial</span></a>` : ''}
    ${installed() ? '' : `<button type="button" data-action="install"><span class="side-icon">${icon('install',18)}</span><span>Instalar no celular</span></button>`}
    <button type="button" data-action="logout"><span class="side-icon">${icon('exit',18)}</span><span>Sair</span></button>
    <button type="button" class="side-user" data-action="account" aria-label="Minha conta"><span class="avatar" aria-hidden="true">${e(initials)}</span>
      <span><b>${e(state.session.name)}</b><small>${roles[state.session.role]} · Minha conta</small></span></button></div></aside>
    <main class="main"><div class="topbar"><span class="mobile-brand">${logo}</span><div class="actions">
      <button type="button" class="search-trigger" data-action="palette" aria-label="Buscar e ir para (Ctrl+K)">${icon('search',17)}
        <span>Buscar processo, cliente, ação…</span><span class="kbd">${/Mac|iPhone|iPad/.test(navigator.platform) ? '⌘' : 'Ctrl'} K</span></button>
      <div class="topbar-end">${timerBadge()}
      <button type="button" class="office-bell" data-action="inbox" title="Notificações">${icon('bell',19)}<span></span></button></div></div></div>
      <div class="content${view !== lastView ? ' view-enter' : ''}">${views[view]()}</div></main>${island(active)}</div>`;
  lastView = view;
  paintBulk();
  paintBell();
  if (lastSeen===undefined) checkInbox();
  if (location.hash==='#avisos') {
    window.history.replaceState(null,'',location.pathname);
    openInbox().catch(error=>notify(error.message));
  }
}

// Celular: menu em ilha fixo embaixo, com os quatro primeiros módulos e o botão Mais.
const installed = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
const allowedNavs = () => navs.filter(n => n[3].split(' ').includes(state.session.role));
function island(active) {
  const all = allowedNavs();
  const main = all.slice(0,4);
  const more = !main.some(n => n[0] === active);
  return `<nav class="island" aria-label="Menu principal">${main.map(([key,,glyph,,short]) =>
    `<button type="button" data-action="nav" data-id="${key}" ${active === key ? 'aria-current="page"' : ''}>
      <span class="island-icon">${icon(glyph, 22)}</span><span>${short}</span></button>`).join('')}
    <button type="button" data-action="more" ${more ? 'aria-current="page"' : ''}>
      <span class="island-icon">${icon('grid', 22)}</span><span>Mais</span></button></nav>`;
}
function moreMenu() {
  const active = state.view === 'case' ? 'cases' : state.view;
  modal('Menu', `<div class="menu-grid">${allowedNavs().map(([key,label,glyph]) =>
    `<button type="button" class="secondary" data-action="nav" data-id="${key}" ${active === key ? 'aria-current="page"' : ''}>
      <span class="side-icon">${icon(glyph)}</span>${e(label)}</button>`).join('')}</div>
    <div class="menu-actions">${ibutton('search','Buscar','palette','secondary')}${role('ADMIN') ? `<a class="button secondary" href="${route('/editorial')}">${icon('edit',18)}<span>Painel editorial</span></a>` : ''}
    ${ibutton('user','Minha conta','account','secondary')}${installed() ? '' : ibutton('install','Instalar ERP','install','secondary')}
    ${ibutton('exit','Sair','logout','secondary')}</div>`);
}

const elapsed = start => {
  const seconds = Math.max(0, Math.floor((Date.now() + (state.clockSkew || 0) - new Date(start).getTime()) / 1000));
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60].map(n => String(n).padStart(2,'0')).join(':');
};
const duration = minutes => `${Math.floor(minutes / 60)}h${minutes % 60 ? String(minutes % 60).padStart(2,'0') : ''}`;
function timerBadge() {
  const t = state.work.running_timer;
  if (!t) return '';
  return `<span class="timer-badge">${icon('clock',18)}<strong data-timer="${e(t.started_at)}">${elapsed(t.started_at)}</strong>
    <span class="meta">${e(t.case_title || t.client)}</span>${button('Parar','timer-stop','','small-button')}</span>`;
}
setInterval(() => document.querySelectorAll('[data-timer]').forEach(el => el.textContent = elapsed(el.dataset.timer)), 1000);
function optionalSelect(name, label, values, selected, prompt) {
  return select(name, label, values, selected, prompt).replace(' required>', '>');
}
function hoursView() {
  const h = state.hours;
  const legal = role('ADMIN','JURIDICO');
  const finance = role('ADMIN','FINANCEIRO');
  const entries = h.entries;
  const sum = (list, f) => list.reduce((total, item) => total + Number(f(item) || 0), 0);
  const billable = entries.filter(t => t.billable);
  const byLawyer = Object.values(entries.reduce((groups, t) => {
    const g = groups[t.account_id] ??= {name:t.lawyer, minutes:0, billable:0, amount:0};
    g.minutes += t.minutes; if (t.billable) { g.billable += t.minutes; g.amount += Number(t.amount || 0); }
    return groups;
  }, {}));
  const running = h.running;
  return titled('Controle de horas','Tempo trabalhado por processo e cliente, com faturamento das horas.',
      (legal && !running ? button('Iniciar cronômetro','timer-start') : '') + (legal ? button('Lançar horas','hours-new','','') : '')) +
    (running ? `<div class="panel alert-panel"><div class="section-head"><h2>Cronômetro rodando:
      <span data-timer="${e(running.started_at)}">${elapsed(running.started_at)}</span></h2>
      <div class="actions">${button('Descartar','timer-discard')}${button('Parar e lançar','timer-stop','','')}</div></div>
      <p class="meta">${e(running.case_title || running.client)} · ${e(running.description)}</p></div>` : '') +
    `<div class="panel period"><label>De<input type="date" id="hours-from" value="${e(String(h.from).slice(0,10))}"></label>
      <label>Até<input type="date" id="hours-until" value="${e(String(h.until).slice(0,10))}"></label>${button('Filtrar','hours-period','','')}
      ${legal && !h.rate && !role('ADMIN') ? '<p class="meta">Seu valor da hora ainda não foi definido pela administração.</p>' : ''}</div>` +
    `<div class="ledger">${metric('Horas no período',duration(sum(entries,t => t.minutes)))}
      ${metric('Horas faturáveis',duration(sum(billable,t => t.minutes)))}${metric('Valor das horas faturáveis',currency(sum(billable,t => t.amount)))}
      ${finance ? metric('A faturar (todos os períodos)',currency(sum(h.unbilled,c => c.amount))) : ''}</div>` +
    (finance ? panel('Horas a faturar por cliente',table(['Cliente','Horas:num','Valor:num',''],h.unbilled.map(c => [
      e(c.client),duration(Number(c.minutes)),currency(c.amount) + (c.missing_rate ? `<div class="meta">Há advogado sem valor da hora</div>` : ''),
      button('Faturar','hours-bill',c.client_id)]),'Nenhuma hora pendente de faturamento.')) : '') +
    panel('Lançamentos do período',table(['Data','Advogado','Cliente e processo','Atividade','Duração:num','Valor:num',''],entries.map(t => [
      date(t.work_date),e(t.lawyer),detail(t.client,t.case_title || 'Sem processo'),e(t.description),duration(t.minutes),
      t.billable ? currency(t.amount) + `<div class="meta">${t.invoice_id ? 'Faturado' : 'A faturar'}</div>` : tag('Não faturável'),
      !t.invoice_id && legal && (role('ADMIN') || t.account_id === state.session.id) ?
        rowActions(button('Editar','hours-edit',t.id),button('Remover','hours-remove',t.id)) : ''
    ]),'Nenhuma hora lançada no período.')) +
    panel('Resumo por advogado',table(['Advogado','Horas:num','Faturáveis:num','Valor faturável:num'],byLawyer.map(g => [
      e(g.name),duration(g.minutes),duration(g.billable),currency(g.amount)]),'Sem lançamentos no período.'));
}
function hoursForm(t = {}, caseId = '') {
  const minutes = Number(t.minutes || 0);
  formDialog(t.id ? 'Editar lançamento' : 'Lançar horas',
    optionalSelect('caseId','Processo',caseOptions(),t.case_id || caseId,'Sem processo (só cliente)')
      + optionalSelect('clientId','Cliente (quando não há processo)',clientOptions(),t.client_id,'Selecione')
      + dateInput('workDate','Data do trabalho',t.work_date ? String(t.work_date).slice(0,10) : today())
      + `<div class="two-cols">${input('hours','Horas',{type:'number',value:t.id ? Math.floor(minutes/60) : 0,extra:'min="0" max="24"'})}
        ${input('minutes','Minutos',{type:'number',value:t.id ? minutes % 60 : 30,extra:'min="0" max="59"'})}</div>`
      + textarea('description','Atividade realizada',t.description,true)
      + checkbox('billable','Cobrar do cliente',t.id ? t.billable : true),
    (data, values) => {
      const body = {caseId:values.caseId ? Number(values.caseId) : null, clientId:values.clientId ? Number(values.clientId) : null,
        workDate:values.workDate, minutes:Number(values.hours) * 60 + Number(values.minutes), description:values.description,
        billable:data.has('billable')};
      return t.id ? post('/api/horas/' + t.id,body,'PUT') : post('/api/horas',body);
    });
}

const pending = tasks => tasks.filter(task => !task.completed_at);
const hour = t => t.due_time ? String(t.due_time).slice(0,5) : '';
function taskTable(tasks, inCase = false) {
  // Dentro da ficha do processo a coluna Processo só repetiria o título da página.
  return table(['Compromisso',...(inCase ? [] : ['Processo']),'Data','Situação',''], tasks.map(t => [
    (t.completed_at ? '' : pick(t)) + button(t.title,'task-open',t.id,'table-link') + `<div class="meta">${kindTag(t)}${t.location ? ' ' + e(t.location) : ''}</div>`,
    ...(inCase ? [] : [e(t.case_title || state.currentCase?.case.title)]),
    date(t.due_on) + `<div class="meta">${[hour(t), t.completed_at ? '' : relative(t.due_on)].filter(Boolean).join(' · ')}</div>`,
    t.completed_at ? tag('Concluído','good') + (t.completed_by_name ? `<div class="meta">por ${e(t.completed_by_name)}</div>` : '')
      : t.due_on < today() ? tag('Vencido','bad') : tag('Pendente'),
    t.completed_at ? button('Reabrir','reopen',t.id) : button('Concluir','complete',t.id)
  ]), 'Nenhum compromisso cadastrado.');
}

// Compromissos agrupados por dia: vencidos primeiro, depois hoje, amanhã e os próximos.
const kindTag = t => tag(t.kind, t.kind === 'Prazo' ? 'warn' : t.kind === 'Audiência' ? 'info' : '');
// Caixa para concluir vários de uma vez (barra de ações aparece ao marcar).
const pick = t => role('ADMIN','JURIDICO') ? `<label class="pick"><input type="checkbox" class="task-pick" value="${t.id}" aria-label="Selecionar ${e(t.title)}"></label>` : '';
function dayList(tasks, lateTotal = 0) {
  if (!tasks.length) return empty('Nenhum compromisso em aberto. Prazos lançados pelas intimações aparecem aqui.');
  const groups = [];
  for (const t of tasks) {
    const d = daysFrom(t.due_on);
    const key = d < 0 ? 'late' : String(t.due_on).slice(0,10);
    let g = groups.find(item => item.key === key);
    if (!g) groups.push(g = {key, d, items:[]});
    g.items.push(t);
  }
  const title = g => g.key === 'late' ? 'Vencidos' : g.d === 0 ? 'Hoje' : g.d === 1 ? 'Amanhã'
    : new Intl.DateTimeFormat('pt-BR',{weekday:'long',day:'2-digit',month:'2-digit',timeZone:'UTC'}).format(new Date(g.key + 'T12:00:00Z'));
  return `<ul class="day-list">${groups.map(g => `<li><div class="day-head ${g.key === 'late' ? 'late' : g.d === 0 ? 'now' : ''}">
      ${e(title(g))}<span class="count">${g.key === 'late' && lateTotal > g.items.length ? lateTotal : g.items.length}</span></div>
    ${g.items.map(t => `<div class="task-row">${pick(t)}<span class="task-time ${hour(t) ? '' : 'none'}">${hour(t) || (g.key === 'late' ? date(t.due_on).slice(0,5) : 'dia')}</span>
      <div class="task-main">${button(t.title,'task-open',t.id,'table-link')}
        <span class="meta">${kindTag(t)}${e(t.case_title || '')}${t.location ? ' · ' + e(t.location) : ''}</span></div>
      ${button('Concluir','complete',t.id)}</div>`).join('')}</li>`).join('')}</ul>`;
}

function calendarView(tasks) {
  const month = state.agendaMonth || today().slice(0,7);
  state.agendaMonth = month;
  const [year, number] = month.split('-').map(Number);
  const first = new Date(Date.UTC(year, number - 1, 1));
  const start = new Date(Date.UTC(year, number - 1, 1 - (first.getUTCDay() + 6) % 7));
  const byDay = {};
  // Padrão: só pendentes (concluídos opcionais), até 4 por dia com "+N", prazos e audiências primeiro (C-03).
  const showDone = Boolean(state.agendaDone);
  tasks.filter(t => showDone || !t.completed_at).forEach(t => (byDay[String(t.due_on).slice(0,10)] ||= []).push(t));
  const weight = t => (t.completed_at ? 10 : 0) + ({Prazo:0, 'Audiência':1}[t.kind] ?? 2);
  const label = new Intl.DateTimeFormat('pt-BR',{month:'long',year:'numeric',timeZone:'UTC'}).format(first);
  let cells = '';
  for (let i = 0; i < 42; i++) {
    const day = new Date(start.getTime() + i * 864e5);
    const key = day.toISOString().slice(0,10);
    const all = (byDay[key] || []).sort((a,b) => weight(a) - weight(b) || hour(a).localeCompare(hour(b)));
    const items = all.slice(0, 4);
    cells += `<div class="day ${day.getUTCMonth() !== number - 1 ? 'other' : ''} ${key === today() ? 'today' : ''}">
      <span class="day-number">${day.getUTCDate()}</span>
      ${items.map(t => `<button type="button" class="chip ${t.completed_at ? 'done' : t.kind === 'Audiência' ? 'hearing' : t.kind === 'Prazo' ? 'deadline' : ''}
        ${!t.completed_at && key < today() ? 'late' : ''}" data-action="task-open" data-id="${t.id}" title="${e(t.title + ' · ' + t.case_title)}">
        ${hour(t) ? `<b>${hour(t)}</b> ` : ''}${e(t.title)}</button>`).join('')}
      ${all.length > 4 ? `<button type="button" class="chip more" data-action="agenda-day" data-id="${key}">+${all.length - 4} mais</button>` : ''}</div>`;
  }
  return `<section class="panel calendar"><div class="section-head"><h2>${e(label[0].toUpperCase() + label.slice(1))}</h2>
    <div class="actions">${button(showDone ? 'Ocultar concluídos' : 'Mostrar concluídos','agenda-done')}
      ${button('‹ Anterior','agenda-month',-1)}${button('Hoje','agenda-month',0)}${button('Próximo ›','agenda-month',1)}</div></div>
    <div class="legend"><span class="chip deadline">Prazo</span><span class="chip hearing">Audiência</span><span class="chip">Tarefa</span>
      <span class="chip late">Vencido</span><span class="chip done">Concluído</span></div>
    <div class="month">${['Seg','Ter','Qua','Qui','Sex','Sáb','Dom'].map(d => `<div class="weekday">${d}</div>`).join('')}${cells}</div></section>`;
}

function taskForm(t = {}, caseId = '') {
  formDialog(t.id ? 'Editar compromisso' : 'Novo compromisso',
    (t.id ? '' : select('caseId','Processo',caseOptions(),caseId)) + input('title','Descrição',{value:t.title})
      + select('kind','Tipo',['Prazo','Audiência','Tarefa'],t.kind) + dateInput('dueOn','Data',t.due_on ? String(t.due_on).slice(0,10) : '')
      + input('dueTime','Horário',{type:'time',optional:true,value:hour(t)})
      + input('location','Local ou link (audiências)',{optional:true,value:t.location}),
    (_, data) => {
      const body = {...data, dueTime:data.dueTime || null, caseId:Number(data.caseId || t.case_id)};
      return t.id ? post('/api/tasks/' + t.id,{...body,revision:t.revision},'PUT') : post('/api/tasks',body);
    });
  dateShortcuts(content.querySelector('[name=dueOn]'));
}

// Atalhos abaixo do campo de data: hoje, amanhã e prazos em dias úteis pelo calendário forense do servidor (feriados inclusos).
function dateShortcuts(field) {
  if (!field) return;
  const shift = days => { const d = new Date(today() + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + days); return d.toISOString().slice(0,10); };
  field.closest('label').insertAdjacentHTML('afterend',`<div class="date-chips" role="group" aria-label="Atalhos de data">
    <button type="button" class="chip-button" data-days="0">Hoje</button><button type="button" class="chip-button" data-days="1">Amanhã</button>
    <button type="button" class="chip-button" data-business="5">+5 dias úteis</button><button type="button" class="chip-button" data-business="15">+15 dias úteis</button></div>`);
  field.closest('label').nextElementSibling.addEventListener('click', async event => {
    const chip = event.target.closest('button');
    if (!chip) return;
    if (chip.dataset.days) field.value = shift(Number(chip.dataset.days));
    else {
      chip.disabled = true;
      try { field.value = (await api('/api/prazos/uteis?dias=' + chip.dataset.business)).deadline; }
      catch (error) { notify(error.message); }
      finally { chip.disabled = false; }
    }
    field.dispatchEvent(new Event('change',{bubbles:true}));
  });
}

// Administrador escolhe entre a carteira toda e só os processos em que é responsável ou substituto.
const mineToggle = () => role('ADMIN') ? `<button type="button" class="secondary small-button mine-toggle" data-action="toggle-mine" aria-pressed="${Boolean(state.mine)}">
  ${icon('user',16)}${state.mine ? 'Só os meus' : 'Todos os processos'}</button>` : '';

const views = {
  home() {
    const {tasks,expenses,totals} = state.work;
    const finance = role('ADMIN','FINANCEIRO');
    const legal = role('ADMIN','JURIDICO');
    const received = Number(totals?.paid || 0);
    const outstanding = Number(totals?.total || 0) - received;
    const pendingNotices = Number(state.work.pending_notices || 0);
    const longDate = new Intl.DateTimeFormat('pt-BR',{weekday:'long',day:'numeric',month:'long',year:'numeric',timeZone:'America/Sao_Paulo'}).format(new Date());
    const ledger = `<div class="ledger">${legal ? metric('Compromissos em aberto',state.work.openTasks,'agenda')
        + metric('Intimações a analisar',pendingNotices,'notices',pendingNotices ? 'attention' : '')
        + metric('Processos em andamento',state.work.activeCases,'cases')
      : metric('Clientes cadastrados',state.work.clientCount,'clients')}
      ${finance ? metric('Honorários a receber',currency(outstanding),'finance') + metric('Total recebido',currency(received),'finance') : ''}</div>`;
    const alertCount = (state.work.alerts || []).length;
    const alerts = alertCount ? `<details class="integration-alerts" role="alert"><summary><span class="dot" aria-hidden="true"></span>
        <strong>${alertCount === 1 ? '1 integração com problema' : alertCount + ' integrações com problema'}</strong>
        <span class="meta">Intimações, movimentações ou avisos podem não estar chegando.</span><span class="more">Ver detalhes</span></summary>
        <ul>${state.work.alerts.map(a => `<li>${e(a)}</li>`).join('')}</ul></details>` : '';
    const oldLate = Number(state.work.oldOverdueTasks || 0);
    const lateAll = Number(state.work.overdueTasks || 0);
    const lateShown = (tasks || []).filter(t => !t.completed_at && daysFrom(t.due_on) < 0).length;
    // A Visão geral mostra só alguns vencidos; avisa quantos são ao todo e leva à lista completa.
    const olderNote = legal && lateAll > lateShown ? `<p class="day-more">Mostrando ${count.format(lateShown)} de ${count.format(lateAll)} compromissos vencidos${oldLate ? ` (${count.format(oldLate)} há mais de 30 dias)` : ''}.
        ${button('Ver todos na agenda','agenda-late')}</p>` : '';
    const pendencias = legal ? panel('Intimações do DJEN',`<ul class="side-list">
        <li><span>${pendingNotices ? `<strong>${count.format(pendingNotices)}</strong> aguardando análise` : 'Nenhuma intimação aguardando análise.'}</span>
          ${button(pendingNotices ? 'Analisar' : 'Abrir','nav','notices',pendingNotices ? 'small-button' : 'secondary small-button')}</li>
        <li><span class="meta">O prazo lançado a partir da intimação já entra na agenda, contado em dias úteis.</span></li></ul>`) : '';
    const main = legal
      ? panel('Próximos compromissos',dayList(pending(tasks), lateAll - oldLate) + olderNote,button('Abrir agenda','nav','agenda'))
      : panel('Despesas a pagar',expenseTable(expenses.filter(row => !row.paid_on)),button('Abrir financeiro','nav','finance'));
    // Resumo em uma frase do que pede atenção hoje, em vez de deixar a pessoa somar os números.
    const overdue = Number(state.work.overdueTasks || 0);
    const dueToday = Number(state.work.todayTasks || 0);
    const hour = Number(new Intl.DateTimeFormat('pt-BR',{hour:'numeric',hourCycle:'h23',timeZone:'America/Sao_Paulo'}).format(new Date()));
    const greeting = (hour < 12 ? 'Bom dia' : hour < 18 ? 'Boa tarde' : 'Boa noite') + ', ' + String(state.session.name || '').split(' ')[0];
    const plural = (n, one, many) => `${count.format(n)} ${n === 1 ? one : many}`;
    const todo = legal ? [overdue && plural(overdue,'compromisso vencido','compromissos vencidos'),
      dueToday && plural(dueToday,'para hoje','para hoje'), pendingNotices && plural(pendingNotices,'intimação para analisar','intimações para analisar')].filter(Boolean) : [];
    const summary = longDate[0].toUpperCase() + longDate.slice(1) + ' · ' + (todo.length ? 'Você tem ' + todo.join(', ').replace(/, ([^,]*)$/,' e $1') + '.' : 'Nada pendente para hoje.');
    return titled(greeting,summary,
        legal ? mineToggle() + button('Novo compromisso','task') + button('Novo processo','case-new','','') : button('Nova despesa','expense') + button('Novo contrato','contract','',''))
      + ledger + alerts
      + (legal ? `<div class="today"><div>${main}</div><div>${pendencias}</div></div>` : main);
  },
  cases() {
    return titled('Processos','Carteira de casos judiciais e extrajudiciais.',button('Novo processo','case-new','','')) +
      listTools() + panel('Carteira de processos',table(['Processo','Cliente','Responsável','Situação','Portal'],state.work.cases.map(c => [
        button(c.title,'open-case',c.id,'table-link') + `<div class="meta">${e(c.cnj || c.area)}</div>`,e(c.client),e(c.owner),
        tag(c.status,c.status === 'Encerrado' ? 'good' : ''),tag(c.shared ? 'Disponível' : 'Privado',c.shared ? 'good' : '')
      ]), 'Cadastre o primeiro processo para acompanhar o caso.'));
  },
  agenda() {
    const calendarMode = state.agendaMode !== 'list';
    return titled('Prazos e agenda','Prazos, audiências e tarefas da equipe.',
      mineToggle() + button(calendarMode ? 'Ver em lista' : 'Ver calendário','agenda-mode') + button('Novo compromisso','task','','')) +
      (calendarMode ? calendarView(state.work.tasks) : listTools() + panel('Compromissos',taskTable(state.work.tasks)));
  },
  templates: () => templatesView(),
  hours: () => hoursView(),
  notices() {
    const {monitors, notices, holidays} = state.notices;
    const pendingNotices = notices.filter(n => n.status === 'Pendente');
    const others = notices.filter(n => n.status !== 'Pendente');
    const noticeRows = list => list.map(n => [
      detail(date(n.published_on),'Disponibilizada ' + date(n.made_available_on)),
      `<strong>${e(n.cnj)}</strong><div class="meta">${n.case_id ? e(n.case_title) : 'Sem processo no ERP'}</div>`,
      detail([n.court,n.notice_type].filter(Boolean).join(' · '),n.organ),
      noticeStatus(n),
      button(n.status === 'Pendente' ? 'Analisar' : 'Abrir','notice',n.id)
    ]);
    const lastSync = monitors.map(m => m.last_sync_at).filter(Boolean).sort().pop();
    return titled('Intimações','Publicações do DJEN (Diário de Justiça Eletrônico Nacional) para as OABs monitoradas.',
        button('Buscar agora','notices-sync','','') + (role('ADMIN') ? button('Monitorar OAB','monitor-new') : '')) +
      (monitors.length ? '' : `<div class="panel alert-panel"><p>Cadastre a OAB dos advogados do escritório para o ERP buscar
        as intimações no DJEN automaticamente.</p></div>`) +
      panel(`Aguardando análise (${state.notices.pending_total})`,noticePager() + table(['Publicação','Processo','Origem','Situação',''],noticeRows(pendingNotices),
        'Nenhuma intimação pendente.' + (lastSync ? ' Última busca em ' + dateTime(lastSync) + '.' : ''))) +
      panel('Tratadas nos últimos 60 dias',table(['Publicação','Processo','Origem','Situação',''],noticeRows(others),
        'Nenhuma intimação tratada recentemente.')) +
      emailsPanel(state.notices.emails, state.notices.mailbox) +
      panel('OABs monitoradas',table(['Advogado','OAB','Última busca','Situação',''],monitors.map(m => [
        e(m.lawyer),e(`${m.oab_number}/${m.oab_uf}`),m.last_sync_at ? dateTime(m.last_sync_at) : 'Ainda não buscada',
        m.last_error ? tag('Falha','bad') + `<div class="meta">${e(m.last_error)}</div>` : tag(m.active ? 'Ativa' : 'Pausada',m.active ? 'good' : ''),
        role('ADMIN') ? button(m.active ? 'Pausar' : 'Reativar','monitor-toggle',m.id) : ''
      ]),'Nenhuma OAB cadastrada.')) +
      panel('Feriados e recesso',`<p class="muted">O cálculo de prazo já desconta fins de semana, feriados nacionais, Carnaval,
        Sexta-feira Santa, Corpus Christi e o recesso de 20/12 a 20/01. Cadastre aqui os feriados locais e as suspensões do tribunal.</p>` +
        table(['Data','Descrição',''],holidays.map(h => [date(h.day),e(h.description),
          role('ADMIN') ? button('Remover','holiday-remove',String(h.day).slice(0,10)) : ''])),
        role('ADMIN') ? button('Novo feriado','holiday-new') : '');
  },
  clients() {
    return titled('Clientes','Cadastros e acessos individuais ao portal.',
      (role('ADMIN','JURIDICO') ? button('Verificar conflito','conflict') : '') + button('Novo cliente','client','','')) +
      listTools() + panel('Carteira de clientes',table(['Cliente','Telefone','Portal',''],state.work.clients.map(c => [
        button(c.name,'client-profile',c.id,'table-link') + `<div class="meta">${e([formatDocument(c.document),c.email].filter(Boolean).join(' · '))}</div>`,e(c.phone || '—'),tag(c.portal_active ? 'Ativo' : 'Sem acesso',c.portal_active ? 'good' : ''),
        role('ADMIN') ? `<div class="actions">${c.portal_active ? button('Revogar','revoke',c.id) :
          button('Gerar convite','invite',c.id)}</div>` : ''
      ])));
  },
  finance() {
    const {invoices, expenses} = state.work;
    const {total,paid,spent} = state.work.totals;
    return titled('Financeiro','Honorários, parcelas, recebimentos e despesas.',
       button('Nova despesa','expense') + button('Novo contrato','contract','','')) +
      `<div class="ledger">${metric('A receber',currency(total-paid))}${metric('Recebido',currency(paid))}
       ${metric('Despesas pagas',currency(spent))}${metric('Entradas menos saídas',currency(paid-spent))}</div>` +
      listTools() + panel('Parcelas de honorários',table(['Honorários','Vencimento','Valor:num','Saldo:num','Situação',''],invoices.map(i => [
        button(i.description,'invoice',i.id,'table-link') + `<div class="meta">${e(i.client)} · Parcela ${i.installment}</div>`,
        Number(i.amount) > Number(i.paid) ? when(i.due_on) : date(i.due_on),currency(i.amount),
        currency(Number(i.amount)-Number(i.paid)),dueStatus(i),
        Number(i.amount) > Number(i.paid) ? button('Registrar baixa','receipt',i.id) : ''
      ]),'Nenhuma parcela encontrada com esses filtros.')) + panel('Despesas e repasses',expenseTable(expenses));
  },
  contracts() {
    return titled('Contratos','Honorários do rascunho à assinatura. Ao aprovar, as parcelas vão para o Financeiro.',
      button('Novo contrato','contract','','')) +
      listTools() + panel('Contratos de honorários',table(['Contrato','Cliente','Valor:num','Situação'],state.work.contracts.map(c => [
        button(c.description,'contract-detail',c.id,'table-link') + `<div class="meta">Contrato nº ${c.id}</div>`,e(c.client),currency(c.total),
        tag(c.status,c.status === 'Ativo' ? 'good' : c.status === 'Assinado' ? 'info' : ['Rascunho','Aguardando assinatura'].includes(c.status) ? 'warn' : '')
      ]),'Nenhum contrato cadastrado.'));
  },
  leads() {
    return titled('Interessados','Acompanhe os contatos do site e as conversões.',
      button('Novo interessado','lead-new','','')) +
      panel('Oportunidades',table(['Nome','Origem','Responsável','Retorno','Situação'],state.work.leads.map(l => [
        button(l.name,'open-lead',l.id,'table-link') + `<div class="meta">${e(l.email)}</div>`,
        e(l.source) + (l.requested_service ? `<div class="meta">${e(l.requested_service)}</div>` : ''),e(l.owner || 'Sem responsável'),date(l.next_contact_on || l.intake_due),
        tag(l.status,l.converted_at ? 'good' : '')
      ]), 'Nenhum interessado cadastrado.'));
  },
  support() {
    return titled('Atendimentos do portal','Solicitações enviadas por clientes autenticados.') +
      panel('Solicitações',table(['Assunto','Cliente','Entrada','Prazo de triagem','Situação'],state.work.support.map(r => [
        button(r.subject,'support',r.id,'table-link'),e(r.client),date(r.created_at),
        r.intake_due && !['Respondida','Encerrada'].includes(r.status) ? when(r.intake_due) : date(r.intake_due),
        tag(r.status,{Recebida:'warn','Em atendimento':'info',Respondida:'good'}[r.status] || '')
      ]),'Nenhuma solicitação disponível.'));
  },
  team() {
    return titled('Equipe e acessos','Perfis internos e histórico de alterações.',
      button('Novo usuário','team','','')) +
      panel('Usuários',table(['Pessoa','Perfil','Acesso','Segurança','Valor da hora:num',''],state.work.team.map(a => [
        detail(a.name,a.email),e(roles[a.role]),tag(a.enabled ? 'Ativo' : 'Suspenso',a.enabled ? 'good' : ''),
        (a.totp_enabled ? tag('2 etapas','good') : tag('Só senha')) + (a.locked ? ' ' + tag('Bloqueado','bad') : '')
          + (a.last_login_at ? `<div class="meta">Último acesso ${date(a.last_login_at)}</div>` : ''),
        a.hourly_rate ? currency(a.hourly_rate) : '—',
        rowActions(a.locked ? button('Desbloquear','team-unlock',a.id) : button('Valor da hora','team-rate',a.id),
          a.locked ? button('Valor da hora','team-rate',a.id) : '',
          ['ADMIN','JURIDICO'].includes(a.role) ? button('Transferir carteira','team-handover',a.id) : '',
          a.totp_enabled ? button('Redefinir 2 etapas','team-2fa',a.id) : '',
          button(a.enabled ? 'Suspender acesso' : 'Reativar acesso','team-toggle',a.id))
      ]))) + integrationsPanel() + panel('Atividade recente',table(['Data','Responsável','Ação','Registro'],state.work.audit.map(a => [
        date(a.created_at),e(a.actor || 'Portal / integração'),e(a.action),e(a.entity + ' #' + a.entity_id)
      ])));
  },
  case() {
    const data = state.currentCase;
    const c = data.case;
    const open = data.tasks.filter(t => !t.completed_at);
    const late = open.filter(t => String(t.due_on).slice(0,10) < today()).length;
    const dueToday = open.filter(t => String(t.due_on).slice(0,10) === today()).length;
    const canBackup = role('ADMIN') || c.owner_id === state.session.id;
    const tarjas = [
      late ? `<span class="bad">${late} compromisso${late > 1 ? 's' : ''} vencido${late > 1 ? 's' : ''}</span>` : '',
      dueToday ? `<span class="warn">Compromisso vence hoje</span>` : '',
      c.status === 'Suspenso' ? '<span class="info">Processo suspenso</span>' : '',
      c.status === 'Encerrado' ? '<span class="good">Processo encerrado</span>' : ''].join('');
    const field = (label, value, cls = '') => `<div class="${cls}"><dt>${e(label)}</dt><dd>${value}</dd></div>`;
    const more = [
      courtPortal(c.cnj) ? ['Protocolar no tribunal','protocol'] : null,
      state.work.running_timer ? null : ['Iniciar cronômetro','timer-start'],
      ['Lançar horas','hours-case'],
      ['Anexar documento','upload'],
      c.cnj ? ['Atualizar pelo DataJud','datajud'] : null,
      canBackup ? [data.people?.backup ? 'Trocar substituto' : 'Definir substituto','case-backup'] : null,
      ['Histórico de alterações','case-history'],
      ['Editar processo','case-edit']
    ].filter(Boolean);
    const menu = `<details class="menu"><summary class="button secondary">${icon('dots',18)}<span>Mais ações</span></summary>
      <div class="menu-pop">${more.map(([label, action]) => `<button type="button" data-action="${action}" data-id="${c.id}">${e(label)}</button>`).join('')}</div></details>`;
    return `<div class="record">${titled(c.title,'',menu + button('Gerar documento','template-case',c.id) + button('Registrar andamento','update',c.id,''),
        `<button type="button" class="crumb" data-action="nav" data-id="cases">${icon('back',14)}Processos</button>`)}
      ${tarjas ? `<div class="tarjas" role="status">${tarjas}</div>` : ''}
      <dl class="autuacao">
        ${field('Número CNJ', c.cnj ? e(c.cnj) : '<span class="muted">Sem número CNJ</span>', 'cnj span-2')}
        ${field('Cliente', data.people?.client ? button(data.people.client,'client-profile',c.client_id,'table-link') : '—')}
        ${field('Área', e(c.area))}
        ${field('Situação', tag(c.status, c.status === 'Encerrado' ? 'good' : c.status === 'Suspenso' ? 'info' : ''))}
        ${field('Responsável', e(data.people?.owner || '—'))}
        ${field('Substituto', e(data.people?.backup || 'Nenhum'))}
        ${field('Portal do cliente', tag(c.shared ? 'Visível' : 'Privado', c.shared ? 'good' : ''))}
      </dl></div>
      <div class="record-grid"><div>
      ${panel('Compromissos',taskTable(data.tasks,true),button('Novo compromisso','task',c.id),open.length ? open.length + ' em aberto' : '')}
      ${panel('Andamentos',data.updates.length ? `<ul class="timeline">${data.updates.map(u => `<li>
        <div class="actions"><span class="meta">${date(u.created_at)}</span>${tag(u.shared ? 'Compartilhado no portal' : 'Interno', u.shared ? 'good' : '')}</div>
        <p class="preline">${e(u.description)}</p></li>`).join('')}</ul>` : empty('Nenhum andamento registrado. Use "Registrar andamento" para anotar o que aconteceu no processo.'),
        button('Registrar andamento','update',c.id),data.updates.length || '')}
      ${panel('Documentos',table(['Arquivo','Versão','Visibilidade',''],data.documents.map(d => [
        `<strong>${e(d.name)}</strong>`,e(d.version),tag(d.shared ? 'Compartilhado' : 'Privado',d.shared ? 'good' : ''),
        rowActions(download(d.id),button('Nova versão','version',d.id),button('Assinar com certificado','doc-a1',d.id),
          button(d.shared ? 'Revogar acesso no portal' : 'Compartilhar no portal','sharing',d.id))
      ]),'Nenhum documento anexado.'),button('Anexar documento','upload',c.id),data.documents.length || '')}
      ${movementsPanel(c, data.movements)}
      </div><div>
      ${panel('Anotações internas',`<div class="details"><p class="preline">${e(c.notes || 'Sem anotações internas.')}</p></div>`,button('Editar','case-edit',c.id))}
      ${panel('Partes',data.parties.length ? `<ul class="side-list parties">${data.parties.map(p => `<li><span>
        <strong>${e(p.name)}</strong><span class="meta">${tag(p.kind,p.kind === 'Parte contrária' ? 'warn' : '')}
        ${[e(formatDocument(p.document)), p.lawyer && 'Adv. ' + e(p.lawyer)].filter(Boolean).join(' · ')}</span></span>
        ${button('Remover','party-remove',p.id,'small-button secondary')}</li>`).join('')}</ul>`
        : empty('Cadastre a parte contrária para o controle de conflito de interesses.'),
        button('Adicionar parte','party-new',c.id),data.parties.length || '')}
      ${state.caseSignatures?.length ? panel('Assinaturas eletrônicas',signatureTable(state.caseSignatures)) : ''}
      </div></div>`;
  }
};

const formatDocument = d => !d ? '' : d.length === 11 ? d.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/,'$1.$2.$3-$4')
  : d.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/,'$1.$2.$3/$4-$5');
const address = c => [[c.address_street,c.address_number].filter(Boolean).join(', '),c.address_complement,c.address_district,
  [c.address_city,c.address_state].filter(Boolean).join('/'),c.address_zip && 'CEP ' + c.address_zip.replace(/(\d{5})(\d{3})/,'$1-$2')]
  .filter(Boolean).join(' · ');

function clientForm(c = {}) {
  const pf = (c.person_type || 'PF') === 'PF';
  const field = (name, label, opts = {}) => input(name, label, {optional:true, ...opts});
  formDialog(c.id ? 'Editar cadastro do cliente' : 'Novo cliente',
    `<fieldset class="choice"><legend>Tipo</legend>
      <label class="check"><input type="radio" name="personType" value="PF" ${pf ? 'checked' : ''}> Pessoa física</label>
      <label class="check"><input type="radio" name="personType" value="PJ" ${pf ? '' : 'checked'}> Pessoa jurídica</label></fieldset>`
    + input('name','Nome completo ou razão social',{value:c.name})
    + field('document','CPF ou CNPJ',{value:formatDocument(c.document),extra:'inputmode="numeric"'})
    + '<div class="pf-only form-grid">' + field('rg','RG',{value:c.rg}) + field('birthDate','Data de nascimento',{type:'date',value:c.birth_date ? String(c.birth_date).slice(0,10) : ''})
      + field('maritalStatus','Estado civil',{value:c.marital_status,extra:'list="estados-civis"'})
      + field('profession','Profissão',{value:c.profession}) + '</div>'
    + '<div class="pj-only form-grid">' + field('representative','Representante legal (nome, cargo e CPF)',{value:c.representative}) + '</div>'
    + field('nationality','Nacionalidade',{value:c.nationality || (c.id ? '' : 'brasileira')})
    + field('email','E-mail',{type:'email',value:c.email}) + field('phone','Telefone / WhatsApp',{type:'tel',value:c.phone})
    + field('addressZip','CEP',{value:c.address_zip,extra:'inputmode="numeric" maxlength="9"'})
    + field('addressStreet','Rua / avenida',{value:c.address_street}) + field('addressNumber','Número',{value:c.address_number})
    + field('addressComplement','Complemento',{value:c.address_complement}) + field('addressDistrict','Bairro',{value:c.address_district})
    + field('addressCity','Cidade',{value:c.address_city}) + field('addressState','UF',{value:c.address_state,extra:'maxlength="2"'})
    + textarea('notes','Observações internas',c.notes)
    + `<datalist id="estados-civis">${['solteiro(a)','casado(a)','divorciado(a)','viúvo(a)','separado(a)','em união estável']
      .map(v => `<option value="${v}">`).join('')}</datalist>`,
    async (_, values) => {
      values.birthDate = values.birthDate || null;
      await post('/api/clients' + (c.id ? '/' + c.id : ''),values,c.id ? 'PUT' : 'POST');
    });
  const form = content.querySelector('form');
  const toggle = () => {
    const isPf = form.personType.value === 'PF';
    form.querySelector('.pf-only').hidden = !isPf;
    form.querySelector('.pj-only').hidden = isPf;
  };
  form.querySelectorAll('[name=personType]').forEach(radio => radio.addEventListener('change', toggle));
  toggle();
  form.addressZip.addEventListener('change', async () => {
    const cep = form.addressZip.value.replace(/\D/g,'');
    if (cep.length !== 8 || form.addressStreet.value) return;
    try {
      const found = await (await fetch(`https://viacep.com.br/ws/${cep}/json/`,{credentials:'omit',referrerPolicy:'no-referrer'})).json();
      if (found.erro) return;
      form.addressStreet.value = found.logradouro || '';
      form.addressDistrict.value = found.bairro || '';
      form.addressCity.value = found.localidade || '';
      form.addressState.value = found.uf || '';
      form.addressNumber.focus();
    } catch {}
  });
}

async function conflictDialog(term = '') {
  const result = term ? await api('/api/conflitos?' + new URLSearchParams({termo:term})) : null;
  modal('Verificar conflito de interesses',`<form class="form-grid">
    <p class="muted">Pesquise o nome ou o CPF/CNPJ da pessoa antes de aceitar um caso. O ERP procura entre clientes,
      partes dos processos (inclusive partes contrárias) e interessados.</p>
    ${input('termo','Nome, CPF ou CNPJ',{value:term})}<p class="form-error" role="alert"></p>
    <div class="actions"><button type="submit">Pesquisar</button></div></form>
    ${result ? (result.alert ? `<div class="panel alert-panel"><p>${e(result.alert)}</p></div>` : '') +
      table(['Pessoa','Relação com o escritório','Onde'],result.matches.map(m => [
        detail(m.name, formatDocument(m.document)),e(m.relation),
        (m.case_id ? button(m.case_title,'open-case',m.case_id,'table-link') : '') +
        (m.client_id && !m.case_id ? button('Abrir ficha','client-profile',m.client_id,'table-link') : '') +
        (m.detail ? `<div class="meta">${e(m.detail)}</div>` : '')
      ]),'') : ''}`);
  bindForm(content.querySelector('form'), async data => conflictDialog(data.get('termo')));
}

// ---------- modelos de documentos ----------
async function templatePick(clientId, caseId) {
  const data = await api('/api/modelos');
  const {contracts} = await api('/api/work/options?clientId=' + clientId);
  formDialog('Gerar documento',
    select('templateId','Modelo',data.templates.map(t => [t.id,t.name]))
      + (contracts.length ? select('contractId','Contrato de honorários (para o modelo de contrato)',contracts.map(c => [c.id,c.description + ' · ' + currency(c.total)]))
        .replace(' required','') : ''),
    async (_, values) => {
      const result = await post(`/api/modelos/${values.templateId}/gerar`,
        {clientId, caseId:caseId || null, contractId:values.contractId ? Number(values.contractId) : null});
      setTimeout(() => documentDialog(result), 50);
    },'Gerar');
}

function documentHtml(title, text) {
  const [head, ...rest] = text.split('\n');
  const paragraphs = rest.join('\n').split(/\n{2,}/).map(p => `<p>${e(p).replace(/\n/g,'<br>')}</p>`).join('');
  return `<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><title>${e(title)}</title><style>
    @page { size: A4; margin: 3cm 2cm 2cm 3cm; }
    body { font-family: 'Times New Roman', serif; font-size: 12pt; line-height: 1.5; color: #000; }
    h1 { font-size: 13pt; text-align: center; margin: 0 0 1.5em; }
    p { text-align: justify; margin: 0 0 1em; }
  </style></head><body><h1>${e(head)}</h1>${paragraphs}</body></html>`;
}

function documentDialog(result) {
  modal(result.title,`<div class="form-grid">
    ${result.missing.length ? `<div class="panel alert-panel"><p>Campos sem dado no cadastro (aparecem como [PREENCHER]):
      ${e(result.missing.join(', '))}. Complete o cadastro ou ajuste o texto abaixo.</p></div>` : ''}
    <p class="muted">Revise o texto antes de usar. Você pode editar aqui mesmo.</p>
    <label>Texto do documento<textarea class="document-text" name="text">${e(result.text)}</textarea></label>
    <div class="actions doc-actions">${(() => {
      // Uma ação principal: guardar no processo quando há processo; senão, imprimir.
      const inCase = result.caseId && !result.contractId;
      const esign = (result.caseId || result.contractId) && state.integrations?.zapsign?.configured;
      return button('Baixar Word','doc-word','','secondary')
        + (inCase ? button('Imprimir / salvar PDF','doc-print','','secondary') + button('Salvar texto no processo','doc-save',result.caseId,'secondary') : '')
        + (esign ? button('Enviar para assinatura eletrônica','doc-esign','','secondary') : '')
        + (inCase ? button('Salvar como PDF no processo','doc-pdf',result.caseId,'') : button('Imprimir / salvar PDF','doc-print','',''));
    })()}</div>
    ${(result.caseId || result.contractId) && !state.integrations?.zapsign?.configured ? '<p class="meta">Assinatura eletrônica pelo celular: peça ao suporte para conectar a conta da ZapSign.</p>' : ''}</div>`);
  state.generated = result;
}
const generatedText = () => content.querySelector('.document-text').value;
const fileName = title => title.normalize('NFD').replace(/[̀-ͯ]/g,'').replace(/[^\w -]+/g,'').trim().slice(0,90) + '.doc';
const wordBlob = () => new Blob(['﻿' + documentHtml(state.generated.title, generatedText())],{type:'application/msword'});

function templatesView() {
  const {templates, office, fields} = state.templates;
  return titled('Modelos de documentos','Procurações, contratos e declarações preenchidos com os dados do cadastro.',
      role('ADMIN') ? button('Novo modelo','template-edit','','') : '') +
    panel('Modelos',table(['Modelo','Atualizado em',''],templates.map(t => [
      role('ADMIN') ? button(t.name,'template-edit',t.id,'table-link') : e(t.name),date(t.updated_at),
      role('ADMIN') ? rowActions(button('Editar','template-edit',t.id),button('Remover','template-remove',t.id)) : ''])),'') +
    panel('Dados do escritório (usados nos documentos)',`<dl class="facts details">${[['Nome',office.name],['CNPJ',office.document],
      ['Endereço',office.address],['Cidade',[office.city,office.state].filter(Boolean).join('/')],['E-mail',office.email],['Telefone',office.phone]]
      .map(([k,v]) => `<dt>${e(k)}</dt><dd>${e(v || '—')}</dd>`).join('')}</dl>`,
      role('ADMIN') ? button('Editar dados','office-edit') : '') +
    panel('Campos disponíveis',`<p class="muted">Use no texto do modelo entre chaves duplas. A OAB do advogado vem do cadastro
      de OABs monitoradas (menu Intimações).</p><div class="details field-list">${fields.map(f => `<code>{{${e(f)}}}</code>`).join('')}</div>`);
}

function emailsPanel(emails, box) {
  const status = !box.receiving
    ? 'A leitura da caixa de e-mail ainda não está ligada. Peça ao suporte para configurar.'
    : box.last_error ? box.last_error
    : box.last_check_at ? 'Caixa lida em ' + dateTime(box.last_check_at) + '. Os e-mails com número de processo aparecem aqui.'
    : 'Aguardando a primeira leitura da caixa.';
  return panel('E-mails dos tribunais (últimos 60 dias)',`<p class="muted">${e(status)}
      ${box.sending ? '' : ' O envio de avisos por e-mail também não está ligado.'}</p>` +
    table(['Recebido','Assunto','Processo',''],emails.map(m => [
      dateTime(m.received_at),detail(m.subject,m.sender),
      `<strong>${e(m.cnj)}</strong><div class="meta">${m.case_id ? e(m.case_title) : 'Sem processo no ERP'}</div>`,
      `<div class="actions">${button('Ler','email',m.id)}${m.case_id ? button('Abrir processo','open-case',m.case_id) : ''}</div>`
    ]),'Nenhum e-mail com número de processo.'));
}

function movementsPanel(c, movements) {
  const info = [c.court_class, c.court_organ].filter(Boolean).join(' · ');
  const status = !c.cnj ? 'Cadastre o número CNJ para acompanhar as movimentações pelo DataJud.'
    : c.datajud_error ? c.datajud_error
    : c.datajud_checked_at ? `Consultado em ${dateTime(c.datajud_checked_at)}` +
      (c.datajud_updated_at ? ` · base do CNJ atualizada em ${date(c.datajud_updated_at)}` : '')
    : 'Ainda não consultado. A consulta automática roda toda madrugada.';
  const row = m => `<li><div class="actions"><span class="meta">${dateTime(m.happened_at)}</span>${m.instance ? tag(m.instance) : ''}</div>
    <p><strong>${e(m.name)}</strong>${m.complement ? `<br><span class="meta">${e(m.complement)}</span>` : ''}</p></li>`;
  return panel('Movimentações no tribunal (DataJud)',`<div class="details">
      ${info ? `<p><strong>${e(info)}</strong></p>` : ''}<p class="meta">${e(status)}</p>
      <p class="meta">Dados públicos do CNJ, com atraso de dias a semanas em relação ao tribunal. Os prazos vêm das intimações do DJEN.</p></div>
    ${movements.length ? `<ul class="timeline">${movements.slice(0,15).map(row).join('')}</ul>
      ${movements.length > 15 ? `<details class="more"><summary>Ver todas (${movements.length})</summary>
        <ul class="timeline">${movements.slice(15).map(row).join('')}</ul></details>` : ''}` : ''}`,
    c.cnj ? button('Atualizar pelo DataJud','datajud',c.id) : '');
}

const dateTime = value => new Intl.DateTimeFormat('pt-BR',{dateStyle:'short',timeStyle:'short',timeZone:'America/Sao_Paulo'})
  .format(new Date(value));
function noticeStatus(n) {
  if (n.disputed_at && n.status === 'Pendente') return tag('Conferir no DJEN','bad');
  if (n.cancelled) return tag('Cancelada no DJEN','warn');
  if (n.status === 'Descartada') return tag('Descartada');
  if (n.status === 'Tratada') return n.deadline_on ? tag('Prazo ' + date(n.deadline_on),'good') : tag('Ciente','good');
  return n.case_id ? tag('Analisar','warn') : tag('Vincular processo','bad');
}

function noticeDialog(id) {
  const n = state.notices.notices.find(item => item.id === id);
  const info = `<div class="details">
    <div class="actions">${noticeStatus(n)}${n.case_id ? button('Abrir processo','open-case',n.case_id) : ''}
      ${n.link ? `<a class="button secondary small-button" href="${e(n.link)}" target="_blank" rel="noopener noreferrer">Abrir diário</a>` : ''}</div>
    ${n.court || n.organ || n.notice_type || n.class_name ? `<p><strong>${e([n.court,n.organ].filter(Boolean).join(' · '))}</strong><br>
      <span class="meta">${e([n.notice_type,n.class_name].filter(Boolean).join(' · '))}</span></p>` : ''}
    <p>Disponibilizada em ${date(n.made_available_on)} · Publicada em ${date(n.published_on)} ·
      <strong>Prazo começa em ${date(n.term_starts_on)}</strong></p>
    ${n.parties ? `<p class="meta">Partes: ${e(n.parties)}</p>` : ''}
    ${n.lawyers ? `<p class="meta">Advogados intimados: ${e(n.lawyers)}</p>` : ''}
    ${n.disputed_at ? `<div class="panel alert-panel"><p><strong>Atenção:</strong> esta intimação chegou com versões diferentes.
      ${e(n.dispute_note)} Abra o diário e confira antes de lançar o prazo.</p></div>` : ''}
    <p class="meta">Importada ${n.source === 'Servidor' ? 'pelo servidor' : 'pelo navegador' + (n.imported_by_name ? ' de ' + e(n.imported_by_name) : '')}.</p>
    <div class="notice-body preline">${e(n.body || 'Sem texto disponível no DJEN.')}</div></div>`;
  if (n.status !== 'Pendente') {
    modal(n.cnj, info + `<div class="details"><p>${e(n.status)} em ${dateTime(n.handled_at)}.
      ${n.deadline_on ? 'Prazo lançado na agenda para ' + date(n.deadline_on) + '.' : ''}</p>
      ${n.handling_notes ? `<p class="preline">${e(n.handling_notes)}</p>` : ''}</div>`);
    return;
  }
  if (!n.case_id) {
    const options = state.options.cases.map(c => [c.id, c.title + (c.cnj ? ' · ' + c.cnj : '')]);
    modal(n.cnj, info + `<form class="form-grid"><h3>Vincular a um processo do ERP</h3>
      <p class="muted">Processo ainda não cadastrado? Cadastre com este número: a intimação é vinculada automaticamente.
        ${role('ADMIN','JURIDICO') ? button('Cadastrar processo com este número','case-new-cnj',n.cnj,'secondary small-button') : ''}</p>
      ${select('caseId','Processo',options)}<p class="form-error" role="alert"></p>
      <div class="actions">${button('Descartar intimação','notice-discard',id,'secondary')}<button type="submit">Vincular ao processo</button></div></form>`);
    bindForm(content.querySelector('form'), async data => {
      await post(`/api/intimacoes/${id}/vinculo`,{caseId:Number(data.get('caseId'))},'PUT');
      await refresh();
      noticeDialog(id);
      notify('Intimação vinculada. O andamento e a tarefa de análise foram registrados.');
    });
    return;
  }
  if (!role('ADMIN') && n.case_owner_id !== state.session.id) {
    modal(n.cnj, info + `<div class="details"><p class="muted">Esta intimação está vinculada a um processo sob responsabilidade
      de <strong>${e(n.case_owner || 'outro advogado')}</strong>. Só o responsável ou a administração lança o prazo, dá ciência ou descarta.</p></div>`);
    return;
  }
  modal(n.cnj, info + `<form class="form-grid"><h3>Lançar o prazo na agenda</h3>
    <p class="muted">Leia a intimação e informe o prazo. O ERP calcula o vencimento a partir do início do prazo,
      descontando fins de semana, feriados e o recesso. Confira sempre o resultado.</p>
    ${input('days','Prazo em dias',{type:'number',value:15,extra:'min="1" max="365"'})}
    ${select('counting','Contagem',[['uteis','Dias úteis (CPC)'],['corridos','Dias corridos']],'uteis')}
    <p class="deadline-preview" aria-live="polite"></p>
    ${input('title','Descrição do prazo',{optional:true,extra:'placeholder="Ex.: Contestação, manifestação sobre laudo…"'})}
    ${textarea('notes','Observações internas')}
    <p class="form-error" role="alert"></p>
    <div class="actions">${button('Descartar','notice-discard',id,'secondary')}${button('Ciente, sem prazo','notice-aware',id,'secondary')}
      <button type="submit">Lançar prazo na agenda</button></div></form>`);
  const form = content.querySelector('form');
  const preview = form.querySelector('.deadline-preview');
  const update = async () => {
    const days = Number(form.days.value);
    if (!days || days < 1) { preview.textContent = ''; return; }
    try {
      const result = await api(`/api/intimacoes/${id}/prazo?` + new URLSearchParams({dias:days,contagem:form.counting.value}));
      preview.innerHTML = `Vencimento estimado: <strong>${date(result.deadline)}</strong>`;
    } catch (error) {
      preview.textContent = error.message;
    }
  };
  form.days.addEventListener('input', update);
  form.counting.addEventListener('change', update);
  update();
  bindForm(form, async data => {
    const result = await post(`/api/intimacoes/${id}/tratamento`,{action:'prazo',days:Number(data.get('days')),
      counting:data.get('counting'),title:data.get('title'),notes:data.get('notes')},'PUT');
    dialog.close();
    await refresh();
    notify('Prazo lançado na agenda para ' + date(result.deadline) + '.');
  });
}

function expenseTable(expenses) {
  return table(['Despesa','Vencimento','Valor:num','Situação',''],expenses.map(x => [
    detail(x.description,x.category),x.paid_on ? date(x.due_on) : when(x.due_on),currency(x.amount),
    x.paid_on ? tag('Paga em ' + date(x.paid_on),'good') : tag(x.due_on < today() ? 'Vencida' : 'Em aberto',x.due_on < today() ? 'bad' : ''),
    x.paid_on ? '' : button('Registrar pagamento','expense-pay',x.id)
  ]), 'Nenhuma despesa a exibir.');
}

let installPrompt;
if (!editorial) {
  const manifest = document.createElement('link');
  manifest.rel = 'manifest';
  manifest.href = route(portal ? '/portal/manifest.webmanifest' : '/manifest.webmanifest');
  document.head.append(manifest);
  const appleIcon = document.createElement('link');
  appleIcon.rel = 'apple-touch-icon';
  appleIcon.href = route('/portal/icon-192.png');
  document.head.append(appleIcon);
  if ('serviceWorker' in navigator) navigator.serviceWorker.register(route(portal ? '/portal/sw.js' : '/sw.js')).catch(() => {});
  window.addEventListener('beforeinstallprompt', event => {
    event.preventDefault();
    installPrompt = event;
  });
}

function renderPortal(data) {
  state.portalData = data;
  const open = data.invoices.reduce((sum,i) => sum + Number(i.amount) - Number(i.paid),0);
  const paid = data.receipts.reduce((sum,r) => sum + Number(r.amount),0);
  app.innerHTML = `<main class="portal"><header>${logo}<div class="actions">
    ${installed() ? '' : ibutton('install','Instalar no celular','install','gold')}${ibutton('user','Minha conta','account','secondary')}${ibutton('exit','Sair','logout','secondary')}</div></header>
    <div class="content">${titled('Área do cliente','Olá, ' + state.session.name.split(' ')[0] + '. Aqui está o que importa hoje.')}
    ${portalHero(data)}
    <div class="ledger">${metric('Processos compartilhados',data.cases.length)}${metric('Saldo a pagar',currency(open))}
    ${metric('Pagamentos registrados',currency(paid))}</div>
    ${panel('Meus processos',data.cases.length ? data.cases.map(c => {
      const updates = data.updates.filter(u => u.case_id === c.id);
      const docs = data.documents.filter(d => d.case_id === c.id);
      return `<details class="portal-case" id="caso-${c.id}"><summary>${e(c.title)} ${tag(c.status,c.status === 'Encerrado' ? 'good' : '')}</summary><div class="details">
        <p class="meta">${e(c.cnj ? 'Processo nº ' + c.cnj : c.area)}</p>
        <h3>Andamentos compartilhados</h3>
        ${updates.length ? updates.map(u => `<div><span class="meta">${date(u.created_at)}</span>
          <p class="preline">${e(u.description)}</p></div>`).join('') : '<p class="muted">Nenhum andamento disponível.</p>'}
        ${docs.length ? '<h3>Documentos</h3>' + docs.map(d => `<div class="actions">${download(d.id)} ${e(d.name)}</div>`).join('') : ''}
        </div></details>`;
    }).join('') : empty('O escritório ainda não compartilhou processos com você.'))}
    ${panel('Minhas parcelas',data.invoices.length ? data.invoices.map(i => `<div class="portal-bill">
      <div>${detail(i.description,`Parcela ${i.installment} · Vencimento ${date(i.due_on)}`)}</div>
      <div class="actions"><strong>${currency(Number(i.amount) - Number(i.paid) > 0 ? Number(i.amount) - Number(i.paid) : Number(i.amount))}</strong>${dueStatus(i)}
      ${i.payment_url ? `<a class="button" href="${e(i.payment_url)}" target="_blank" rel="noopener noreferrer">Abrir cobrança</a>` : ''}</div>
      </div>`).join('') : empty('Nenhuma parcela cadastrada.'))}
    ${panel('Contratos disponibilizados',table(['Contrato','Assinatura registrada','Valor'],
      data.contracts.map(c => [e(c.description),date(c.signed_on),currency(c.total)]),'Nenhum contrato compartilhado.'))}
    ${panel('Atendimento',data.requests.length ? `<ul class="timeline">${data.requests.map(r => `<li>
      <div class="actions"><strong>${e(r.subject)}</strong>${tag(r.status)}<span class="meta">${date(r.created_at)}</span></div>
      <p class="preline">${e(r.message)}</p>${r.reply ? `<p class="preline"><strong>Escritório</strong><br>${e(r.reply)}</p>` : ''}</li>`).join('')}</ul>`
      : empty('Você ainda não tem solicitações.'),button('Solicitar atendimento','portal-request'))}
    ${panel('Meus dados',`<div class="details">${data.profile.map(p => detail(p.name,[p.email,p.phone].filter(Boolean).join(' · '))).join('')}</div>`)}
    ${panel('Histórico de pagamentos',table(['Data','Forma','Valor'],data.receipts.map(r =>
      [date(r.paid_on),e(r.method),currency(r.amount)]),'Nenhum pagamento registrado.'))}
    </div></main>`;
}

// Topo do portal: próximo pagamento, última novidade e contato, em cartões grandes para o celular.
function portalHero(data) {
  const next = data.invoices.find(i => Number(i.amount) > Number(i.paid));
  const latest = data.updates[0];
  const latestCase = latest && data.cases.find(c => c.id === latest.case_id);
  const phone = String(data.office?.[0]?.phone || '').replace(/\D/g,'');
  const whatsapp = phone.length >= 10 ? 'https://wa.me/' + (phone.startsWith('55') ? phone : '55' + phone) : '';
  const due = next && (next.due_on < today() ? 'Venceu em ' + date(next.due_on) : 'Vence ' + relative(next.due_on) + ' · ' + date(next.due_on));
  const pay = next ? `<article class="hero-card ${next.due_on < today() ? 'late' : ''}"><span class="hero-kicker">${icon('money',16)}Próximo pagamento</span>
      <strong class="hero-value">${currency(Number(next.amount) - Number(next.paid))}</strong><p class="meta">${e(due)} · Parcela ${e(next.installment)}</p>
      <div class="actions">${next.payment_url ? `<a class="button" href="${e(next.payment_url)}" target="_blank" rel="noopener noreferrer">Pagar agora</a>` : ''}
      ${next.pix_payload ? `<button type="button" class="secondary" data-action="copy-pix" data-id="${next.id}">Copiar Pix</button>` : ''}
      ${!next.payment_url && !next.pix_payload ? '<span class="meta">O escritório enviará a forma de pagamento.</span>' : ''}</div></article>`
    : `<article class="hero-card done"><span class="hero-kicker">${icon('check',16)}Pagamentos</span><strong class="hero-value">Tudo em dia</strong>
      <p class="meta">Nenhuma parcela em aberto.</p></article>`;
  const news = latest ? `<article class="hero-card"><span class="hero-kicker">${icon('folder',16)}Última novidade · ${relative(latest.created_at) || date(latest.created_at)}</span>
      <strong class="hero-title">${e(latestCase?.title || 'Seu processo')}</strong><p class="hero-text">${e(String(latest.description).slice(0,180))}${String(latest.description).length > 180 ? '…' : ''}</p>
      <div class="actions"><button type="button" class="secondary" data-action="portal-case" data-id="${latest.case_id}">Ver processo</button></div></article>`
    : `<article class="hero-card"><span class="hero-kicker">${icon('folder',16)}Seu processo</span><strong class="hero-title">Sem novidades ainda</strong>
      <p class="hero-text">Quando o escritório registrar um andamento, ele aparece aqui.</p></article>`;
  const talk = `<article class="hero-card"><span class="hero-kicker">${icon('message',16)}Falar com o escritório</span>
      <strong class="hero-title">Dúvidas sobre o processo?</strong><p class="hero-text">Responderemos pelo portal${whatsapp ? ' ou pelo WhatsApp' : ''}.</p>
      <div class="actions">${whatsapp ? `<a class="button" href="${whatsapp}" target="_blank" rel="noopener noreferrer">WhatsApp</a>` : ''}
      <button type="button" class="${whatsapp ? 'secondary' : ''}" data-action="portal-request">Enviar mensagem</button></div>
      ${pushSupported() ? `<button type="button" class="link-button" data-action="portal-push">Receber avisos neste celular</button>` : ''}</article>`;
  return `<section class="portal-hero" aria-label="Resumo">${pay}${news}${talk}</section>`;
}

function caseForm(editing, preset = {}) {
  const c = editing ? state.currentCase.case : preset;
  const owners = state.work.team.filter(person => person.enabled && ['ADMIN','JURIDICO'].includes(person.role));
  // Processo novo já vem com quem está cadastrando como responsável.
  const ownerId = editing ? c.owner_id : owners.some(o => o.id === state.session.id) ? state.session.id : '';
  const assignment = role('ADMIN') ? select('ownerId','Responsável',owners.map(a => [a.id,a.name]),ownerId) : '';
  const fields = (editing ? assignment : select('clientId','Cliente',clientOptions()) + assignment)
    + input('title','Título do processo',{value:c.title})
    + input('cnj','Número CNJ',{value:c.cnj,optional:true,extra:'placeholder="0000000-00.0000.0.00.0000"'})
    + select('area','Área de atuação',areas,c.area)
    + (editing ? select('status','Situação',['Em andamento','Suspenso','Encerrado'],c.status) : '')
    + textarea('notes','Anotações internas',c.notes) + checkbox('shared','Disponibilizar processo no portal',c.shared);
  formDialog(editing ? 'Editar processo' : 'Novo processo',fields,async (data, values) => {
    values.shared = data.has('shared');
    if (editing) {
      if (values.ownerId) values.ownerId = Number(values.ownerId);
      await post('/api/cases/' + c.id,{...values,revision:c.revision},'PUT');
      return;
    }
    values.clientId = Number(values.clientId);
    if (values.ownerId) values.ownerId = Number(values.ownerId);
    const created = await post('/api/cases',values);
    state.currentCase = {case:{id:created.id}};
    state.view = 'case';
  });
}

const signerStatus = s => s === 'signed' ? tag('Assinou','good') : s === 'refused' ? tag('Recusou','bad') : tag('Pendente','warn');
function signatureTable(list) {
  return table(['Documento','Signatários','Situação',''],list.map(r => {
    const signers = JSON.parse(r.signers || '[]');
    return [detail(r.title,'Enviado em ' + date(r.created_at)),
      signers.map(s => `<div>${e(s.name)} ${signerStatus(s.status)}${s.status !== 'signed' && s.sign_url ?
        ` <button type="button" class="table-link" data-action="copy-link" data-id="${e(s.sign_url)}">copiar link</button>` : ''}</div>`).join(''),
      tag(r.status,r.status === 'Assinado' ? 'good' : r.status === 'Recusado' ? 'bad' : 'warn') + (r.last_error ? `<div class="meta">${e(r.last_error)}</div>` : ''),
      r.status === 'Enviado' ? button('Atualizar situação','esign-refresh',r.id) : ''];
  }),'Nenhum envio.');
}
function integrationsPanel() {
  const i = state.integrations || {};
  const row = (name, on, detailText, pending) => [e(name), on ? tag(detailText || 'Ativa','good') : tag('Não configurada'), e(on ? '' : pending)];
  const log = state.whatsappLog;
  return panel('Integrações',table(['Serviço','Situação','Para ativar'],[
    row('E-mail do escritório',i.email?.configured,'','Peça ao suporte para ligar o envio e a leitura do e-mail do escritório.'),
    row('Boleto e Pix (Asaas)',i.asaas?.configured,i.asaas?.sandbox ? 'Ambiente de teste' : 'Ativa','Abra uma conta no Asaas e peça ao suporte para conectá-la.'),
    row('Nota fiscal de serviço (Asaas)',i.asaas?.notes,i.asaas?.automaticNote ? 'Emissão automática ao receber' : 'Emissão manual','Cadastre a prefeitura no Asaas e informe ao suporte o código do serviço.'),
    row('Assinatura eletrônica (ZapSign)',i.zapsign?.configured,i.zapsign?.sandbox ? 'Ambiente de teste' : 'Ativa','Abra uma conta na ZapSign e peça ao suporte para conectá-la.'),
    row('WhatsApp oficial (Meta)',i.whatsapp?.configured,i.whatsapp?.inbound ? 'Envio e recebimento' : 'Só envio','Aprove o número e as mensagens-modelo na Meta e peça ao suporte para conectar.')
  ])) + (log && (log.sent.length || log.received.length) ? panel('WhatsApp',table(['Data','Cliente','Mensagem','Situação'],[
    ...log.received.map(m => [dateTime(m.received_at),e(m.client || m.sender_name || m.phone),e(m.body),tag(m.request_id ? 'Virou atendimento' : 'Virou interessado')]),
    ...log.sent.map(m => [dateTime(m.created_at),e(m.client || '—'),e(m.summary),
      m.sent_at ? tag('Enviada','good') : m.last_error ? tag('Falhou','bad') + `<div class="meta">${e(m.last_error)}</div>` : tag('Na fila','warn')])
  ].slice(0,40))) : '');
}
// Portais de peticionamento pelo número CNJ (segmento J e tribunal TR em NNNNNNN-DD.AAAA.J.TR.OOOO).
function courtPortal(cnj) {
  const m = /^\d{7}-\d{2}\.\d{4}\.(\d)\.(\d{2})\.\d{4}$/.exec(cnj || '');
  if (!m) return null;
  const [, j, tr] = m;
  const n = Number(tr);
  if (j === '8' && tr === '26') return ['e-SAJ do TJSP (peticionamento eletrônico)','https://esaj.tjsp.jus.br/petpg/'];
  if (j === '8' && tr === '13') return ['PJe do TJMG','https://pje.tjmg.jus.br/pje/login.seam'];
  if (j === '5') return [`PJe do TRT da ${n}ª Região`,`https://pje.trt${n}.jus.br/primeirograu/login.seam`];
  if (j === '4' && [1,3,5,6].includes(n)) return [`PJe do TRF da ${n}ª Região`,`https://pje1g.trf${n}.jus.br/pje/login.seam`];
  return null;
}
const chargeStatus = value => ({PENDING:'aguardando pagamento',RECEIVED:'paga',CONFIRMED:'paga',OVERDUE:'vencida',
  REFUNDED:'estornada',RECEIVED_IN_CASH:'paga em dinheiro'})[value] || 'gerada';
function currentInvoice(id) {
  return state.work.invoices.find(row => row.id === id) || (state.selectedInvoice?.id === id && state.selectedInvoice);
}
async function invoiceDialog(id) {
  const i = currentInvoice(id);
  const balance = Number(i.amount) - Number(i.paid);
  const [receipts, charge] = await Promise.all([api('/api/invoices/' + id + '/receipts'), api('/api/invoices/' + id + '/cobranca')]);
  state.invoiceReceipts = receipts;
  const asaas = charge.integration;
  const chargeHtml = charge.charge_id ? `<div class="charge"><div class="actions">${tag('Cobrança ' + chargeStatus(charge.charge_status),'good')}
      <a class="button small-button" href="${e(charge.payment_url)}" target="_blank" rel="noopener noreferrer">Abrir cobrança ↗</a>
      ${charge.boleto_url ? `<a class="button secondary small-button" href="${e(charge.boleto_url)}" target="_blank" rel="noopener noreferrer">Boleto em PDF ↗</a>` : ''}
      ${balance > 0 ? button('Cancelar cobrança','charge-cancel',id) : ''}</div>
      ${charge.pix_payload && balance > 0 ? `<div class="pix">${charge.pix_image ? `<img alt="QR Code Pix" src="data:image/png;base64,${e(charge.pix_image)}">` : ''}
        <div><strong>Pix copia e cola</strong><textarea readonly rows="3">${e(charge.pix_payload)}</textarea>
        ${button('Copiar código Pix','copy-pix',id)}</div></div>` : ''}
      ${balance > 0 ? '<p class="meta">O link já aparece para o cliente no portal. A baixa é automática quando o pagamento é confirmado.</p>' : ''}</div>`
    : asaas.configured ? (balance > 0 ? `<div class="actions">${button('Gerar boleto e Pix','charge-create',id,'')}</div>
      <p class="meta">Cria a cobrança no Asaas${asaas.sandbox ? ' (ambiente de teste)' : ''}. O cliente paga por boleto ou Pix e a baixa é automática.</p>` : '')
    : `<p class="meta">Boleto e Pix automáticos ainda não estão ligados (peça ao suporte para conectar a conta do Asaas). Até lá, use o link de cobrança e a baixa manual.</p>`;
  const notes = charge.notes;
  modal(i.description,`<div class="details"><p>${e(i.client)} · Parcela ${i.installment} · ${date(i.due_on)}</p>
    <div class="actions">${dueStatus(i)}<strong>Saldo ${currency(balance)}</strong></div>
    ${chargeHtml}
    ${!charge.charge_id && i.payment_url ? `<p class="meta">Link de cobrança: <a href="${e(i.payment_url)}" target="_blank" rel="noopener noreferrer">${e(i.payment_url)}</a>. O cliente vê o botão Pagar no portal.</p>` : ''}
    <div class="actions">${balance > 0 ? button('Registrar baixa manual','receipt',id,'') : ''}
    ${charge.charge_id ? '' : button('Configurar link de cobrança','payment-link',id)}
    ${asaas.notes && !notes.some(n => !['Cancelada','Erro'].includes(n.status)) ? button('Emitir nota fiscal','note-issue',id) : ''}</div></div>
    ${notes.length ? panel('Notas fiscais',table(['Data','Número','Situação',''],notes.map(n => [
      date(n.created_at),e(n.number || '—'),tag(n.status,n.status === 'Emitida' ? 'good' : n.status === 'Erro' ? 'bad' : '')
        + (n.error ? `<div class="meta">${e(n.error)}</div>` : ''),
      n.pdf_url ? `<a class="button secondary small-button" href="${e(n.pdf_url)}" target="_blank" rel="noopener noreferrer">PDF ↗</a>` : ''
    ]))) : ''}
    ${panel('Recebimentos',table(['Data','Forma','Valor','Situação'],receipts.map(r => [
      date(r.paid_on),e(r.method),currency(r.amount),
      r.reversed_at ? tag('Estornado') + `<div class="meta">${e(r.reversal_reason)}</div>`
        : button('Estornar','reverse',r.id,'danger small-button')
    ]),'Nenhuma baixa registrada.'))}`);
}

function renderEditorial(articles) {
  state.articles = articles;
  app.innerHTML = `<main class="portal"><header>${logo}<div class="actions">
    ${role('ADMIN') ? `<a class="button secondary" href="${route('/')}">${icon('back',16)}<span>Voltar ao ERP</span></a>` : ''}${ibutton('user','Minha conta','account','secondary')}${ibutton('exit','Sair','logout','secondary')}</div></header>
    <div class="content">${titled('Painel editorial','Prepare, revise e publique os artigos do escritório.',
      button('Editar conteúdo institucional','site-content') + button('Novo artigo','article','',''))}
    ${panel('Artigos',table(['Título','Situação','Atualização',''],articles.map(a => [
      button(a.title,'article',a.id,'table-link'),tag(a.published_at ? 'Publicado' : 'Rascunho',a.published_at ? 'good' : 'warn'),
      date(a.updated_at),button('Editar','article',a.id)
    ]),'Crie o primeiro artigo do escritório.'))}</div></main>`;
}

function interactionHistory(interactions) {
  return panel('Histórico de atendimentos',interactions.length ? `<ul class="timeline">${interactions.map(i => `<li>
    <strong>${e(i.subject)}</strong><div class="meta">${date(i.happened_at)} · ${e(i.channel)} · ${e(i.owner)}</div>
    <p class="preline">${e(i.description)}</p>${i.next_steps ? `<p class="preline">${e(i.next_steps)}</p>` : ''}
    </li>`).join('')}</ul>` : empty('Nenhum atendimento registrado.'));
}

// Data e hora atuais no formato do campo datetime-local (horário do aparelho).
const localNow = () => { const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0,16); };
function interactionDialog(url) {
  formDialog('Registrar atendimento',
    select('channel','Canal',['Presencial','Telefone','WhatsApp','E-mail','Videoconferência','Consulta','Administrativo','Outro'])
      + input('happenedAt','Data e horário',{type:'datetime-local',value:localNow()})
      + input('durationMinutes','Duração em minutos',{type:'number',value:0,extra:'min="0" max="1440"'})
      + input('subject','Assunto') + textarea('description','Descrição','',true) + textarea('nextSteps','Providências'),
    (_, values) => post(url,{...values,happenedAt:new Date(values.happenedAt).toISOString(),
      durationMinutes:Number(values.durationMinutes)}));
}

async function searchDialog(query = '', category = 'Todos', page = 0) {
  const result = query.trim().length >= 2
    ? await api('/api/search?' + new URLSearchParams({q:query,category,page})) : null;
  modal('Buscar no ERP',`<div class="form-grid"><form id="global-search" class="form-grid">
    ${input('q','Termo de busca',{value:query,extra:'minlength="2" maxlength="120"'})}
    ${select('category','Categoria',['Todos','Clientes','Processos','Documentos','Agenda','Oportunidades','Contratos'],category)}
    <p class="form-error" role="alert"></p><button type="submit">Pesquisar</button></form>
    ${result ? table(['Resultado','Categoria'],result.items.map(item => [
      button(item.label,item.action,item.id,'table-link') + `<div class="meta">${e(item.description)}</div>`,e(item.category)])) : ''}
    ${result ? `<div class="actions">${page ? '<button id="prev-search">Anterior</button>' : ''}
      ${result.hasNext ? '<button id="next-search">Próxima</button>' : ''}</div>` : ''}</div>`);
  bindForm(content.querySelector('#global-search'), async data => searchDialog(data.get('q'),data.get('category')));
  const move = next => searchDialog(query,category,next).catch(error => notify(error.message));
  content.querySelector('#prev-search')?.addEventListener('click',() => move(page-1));
  content.querySelector('#next-search')?.addEventListener('click',() => move(page+1));
}

function noticePager() {
  const {pending_total: total, page, pages, page_size: size} = state.notices;
  if (pages <= 1) return '';
  const from = (page - 1) * size + 1, to = Math.min(page * size, total);
  return `<div class="pager"><p class="meta">Mostrando ${from}–${to} de ${total} pendentes, das mais antigas para as mais novas.</p>
    <div class="actions">${page > 1 ? button('Anteriores','notice-page',page - 1) : ''}${page < pages ? button('Próximas','notice-page',page + 1) : ''}</div></div>`;
}

// Central da equipe. O portal e o editorial não carregam a caixa interna.
const inboxPath = '/api/notifications';
const categories = {cases:'Processos e responsáveis',agenda:'Prazos e compromissos',movements:'Andamentos',
  documents:'Documentos',notices:'Intimações',finance:'Pagamentos e estornos',contracts:'Contratos e assinaturas'};
const labels = {title:'Título',cnj:'CNJ',area:'Área',status:'Situação',shared:'Portal',owner_id:'Responsável',
  backup_id:'Substituto',notes:'Anotações',due_on:'Data',due_time:'Hora',kind:'Tipo',location:'Local',
  completed_at:'Conclusão',case_id:'Processo',cancelled:'Cancelamento',disputed_at:'Divergência',reversed_at:'Estorno'};
let unreadCount = 0, lastSeen, checking = false, lastInput = Date.now(), inboxState = {};
for (const event of ['keydown','pointerdown','scroll']) {
  window.addEventListener(event,()=> { lastInput = Date.now(); },{passive:true});
}
function paintBell() {
  const bell = document.querySelector('.office-bell');
  if (!bell) return;
  bell.setAttribute('aria-label', 'Notificações, ' + unreadCount + ' não lidas');
  bell.querySelector('span').textContent = unreadCount > 99 ? '99+' : unreadCount || '';
}
async function checkInbox() {
  if (checking || document.hidden || !document.querySelector('.office-bell') || Date.now()-lastInput>900000) return;
  checking = true;
  try {
    const summary = await api(inboxPath + '/summary');
    const changed = lastSeen !== undefined && summary.latest > lastSeen;
    lastSeen = summary.latest;
    unreadCount = summary.unread;
    paintBell();
    if (changed) {
      if (dialog.open) {
        if (content.querySelector('.office-feed') && !inboxState.history && !inboxState.before) await openInbox();
        else if (!content.querySelector('.office-hint')) {
          const hint = document.createElement('p');
          hint.className = 'office-hint';
          hint.setAttribute('role','status');
          hint.textContent = 'Há novos avisos. Seu formulário foi mantido.';
          content.prepend(hint);
        }
      } else {
        const safe = !document.activeElement?.matches('input,select,textarea') && window.scrollY < 40 &&
          !app.querySelector('form:not(#list-filter)') && !app.querySelector('#list-filter');
        if (safe) await refresh();
        notify('Novos avisos da equipe.',{name:'inbox',id:0,label:'Ver avisos'});
      }
    }
  } catch {
    const badge = document.querySelector('.office-bell span');
    if (badge) {
      badge.textContent = '!';
      badge.parentElement.setAttribute('aria-label','Notificações indisponíveis. Tentar novamente');
    }
  } finally { checking = false; }
}
setInterval(checkInbox,8000);
document.addEventListener('visibilitychange',()=> {if (!document.hidden) checkInbox();});
function changeText(key,value) {
  if (value == null) return '—';
  if (typeof value === 'boolean') return value ? 'Sim' : 'Não';
  if (key === 'due_on') return date(value);
  if (key.endsWith('_at')) return new Date(value).toLocaleString('pt-BR');
  return String(value);
}
function officeItem(item,history) {
  const details = Object.entries(JSON.parse(item.changes)).map(([key,values]) => {
    const diff = Array.isArray(values) ? values.map(v=>e(changeText(key,v))).join(' → ') : 'Alteração registrada';
    return `<div><strong>${e(labels[key] || key)}</strong> · ${diff}</div>`;
  }).join('');
  const fresh = !history && !item.read_at;
  return `<article class="office-item ${fresh ? 'fresh' : ''}">
    <div class="meta">${item.reminder_day && fresh ? tag('Lembrete','warn') + ' ' : ''}${fresh ? '<strong>Não lido</strong> · ' : ''}${e(item.actor || 'Sistema')} · ${e(new Date(item.created_at).toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'}))}</div>
    <h3>${e(item.message)}</h3>${item.case_title ? `<p class="meta">${e(item.case_title)}</p>` : ''}
    ${details ? `<div class="office-diff">${details}</div>` : ''}
    ${history ? '' : `<div class="actions">${button(item.case_id ? 'Abrir processo' : item.invoice_id ? 'Abrir parcela' :
      item.contract_id ? 'Abrir contrato' : 'Ver intimações','inbox-open',item.id)}
      ${fresh ? button('Marcar como lido','inbox-read',item.id) : ''}</div>`}
  </article>`;
}
async function openInbox(history=0,unread=false,before=0) {
  const data = await api(inboxPath + (history ? '/history/'+history : '') + '?' + new URLSearchParams({before,unread}));
  inboxState = {...data,history,unread,before};
  const controls = history ? '' : `<div class="actions">${button(unread?'Ver todos':'Só não lidos','inbox-filter')}
    ${button('Preferências','inbox-settings')}${!before && data.items.length ? button('Marcar todos como lidos','inbox-all') : ''}</div>`;
  modal(history?'Histórico do processo':'Notificações', `${controls}<div class="office-feed">
    ${data.items.map(item=>officeItem(item,history)).join('') || empty(history?'Nenhuma alteração registrada desde a ativação do histórico.':unread?'Nenhum aviso pendente.':'Nenhum aviso nesta página.')}
    </div><div class="actions">${before ? button('Voltar ao início','inbox-first') : ''}
    ${data.more ? button('Mais antigos','inbox-next') : ''}</div>`);
  dialog.scrollTop=0;
  checkInbox();
}
async function markInbox(id,all=false) {
  await post(inboxPath+'/read',{id,all},'PUT');
  await checkInbox();
}
const pushSupported = () => window.isSecureContext && 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
async function pushSettings() {
  if (!pushSupported()) return;
  const registration = await navigator.serviceWorker.getRegistration(route('/'));
  if (!registration?.active) return;
  const sub = await registration.pushManager.getSubscription();
  const active = sub && (await post(inboxPath+'/push/status',{endpoint:sub.endpoint})).active;
  return {registration,sub,active};
}
async function preferences() {
  const muted = await api(inboxPath+'/preferences');
  const available = Object.entries(categories).filter(([key]) =>
    ['contracts','finance'].includes(key) ? role('ADMIN','FINANCEIRO') : role('ADMIN','JURIDICO'));
  const push = await pushSettings().catch(()=>null);
  formDialog('Preferências de avisos',`<p>Escolha quais alterações de outras pessoas e integrações entram na sua central. O histórico continua disponível. Prazos e compromissos incluem lembretes do dia.</p>
    ${available.map(([key,label])=>checkbox(key,label,!muted.includes(key))).join('')}
    <div class="office-push"><strong>Neste dispositivo</strong>
    ${push ? `<p class="meta">O aviso na tela bloqueada não mostra nomes nem dados do escritório. Ativação por 90 dias.</p>
      ${button(push.active?'Desativar notificações push':'Ativar notificações push','inbox-push')}` :
    '<p class="meta">Push indisponível. Use um navegador compatível em HTTPS ou instale o ERP na tela inicial do celular.</p>'}
    <p role="status" id="push-status"></p></div>`,async form=>{
      await post(inboxPath+'/preferences',available.filter(([key])=>!form.has(key)).map(([key])=>key),'PUT');
    });
  const toggle = content.querySelector('[data-action=inbox-push]');
  if (!toggle) return;
  toggle.removeAttribute('data-action');
  toggle.onclick = async ()=>{
    toggle.disabled=true;
    const info=content.querySelector('#push-status');
    try {
      if (push.active) {
        await post(inboxPath+'/push',{endpoint:push.sub.endpoint,enabled:false},'PUT');
        await push.sub.unsubscribe();
        push.sub=null;
      } else {
        if (await Notification.requestPermission() !== 'granted') throw new Error('Permissão não concedida pelo navegador.');
        const {key}=await api(inboxPath+'/push');
        const bytes=Uint8Array.from(atob(key.replace(/-/g,'+').replace(/_/g,'/')),c=>c.charCodeAt(0));
        push.sub ??= await push.registration.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:bytes});
        await post(inboxPath+'/push',{endpoint:push.sub.endpoint,enabled:true},'PUT');
      }
      push.active=!push.active;
      toggle.textContent=push.active?'Desativar notificações push':'Ativar notificações push';
      info.textContent=push.active?'Avisos ativados neste dispositivo.':'Avisos desativados neste dispositivo.';
    } catch (error) { info.textContent=error.message; }
    finally { toggle.disabled=false; }
  };
}


// Paleta de comandos (Ctrl+K ou "/"): ir para um módulo, criar um registro ou achar qualquer coisa no ERP sem tirar a mão do teclado.
const palette = document.createElement('dialog');
palette.id = 'palette';
palette.setAttribute('aria-label','Buscar e ir para');
palette.innerHTML = `<div class="palette-input">${icon('search',18)}<input type="text" role="combobox" aria-expanded="true" aria-controls="palette-list"
    aria-autocomplete="list" aria-label="Buscar processo, cliente, documento ou ação" placeholder="Buscar processo, cliente, documento ou ação" maxlength="120" autocomplete="off">
    <span class="kbd">Esc</span></div><div class="palette-list" id="palette-list" role="listbox" aria-label="Resultados"></div>
  <div class="palette-foot"><span><span class="kbd">↑</span><span class="kbd">↓</span> escolher</span><span><span class="kbd">Enter</span> abrir</span><span><span class="kbd">Esc</span> fechar</span></div>`;
document.body.append(palette);
softClose(palette);
const paletteInput = palette.querySelector('input');
const paletteList = palette.querySelector('.palette-list');
const plain = text => String(text).normalize('NFD').replace(/[̀-ͯ]/g,'').toLowerCase();
const quickActions = () => [
  ['Novo compromisso','task','calendar','ADMIN JURIDICO'],
  ['Novo processo','case-new','folder','ADMIN JURIDICO'],
  ['Novo cliente','client','userPlus','ADMIN JURIDICO FINANCEIRO'],
  ['Lançar horas','hours-new','clock','ADMIN JURIDICO'],
  ['Iniciar cronômetro','timer-start','clock','ADMIN JURIDICO'],
  ['Verificar conflito de interesses','conflict','scale','ADMIN JURIDICO'],
  ['Buscar intimações no DJEN agora','notices-sync','scale','ADMIN JURIDICO'],
  ['Novo contrato de honorários','contract','contract','ADMIN FINANCEIRO'],
  ['Nova despesa','expense','money','ADMIN FINANCEIRO'],
  ['Minha conta','account','user','ADMIN JURIDICO FINANCEIRO']
].filter(item => item[3].split(' ').includes(state.session.role));
let paletteTimer, paletteSeq = 0, paletteIndex = 0;
const paletteItem = (glyph, label, note, action, id, kind) => `<button type="button" class="palette-item" role="option" tabindex="-1"
  data-action="${e(action)}" data-id="${e(id)}">${icon(glyph,18)}<span>${e(label)}${note ? `<small>${e(note)}</small>` : ''}</span><span class="kind">${e(kind)}</span></button>`;
function paintPalette(found = null) {
  const term = plain(paletteInput.value.trim());
  const match = text => !term || plain(text).includes(term);
  const modules = allowedNavs().filter(n => match(n[1])).map(([key,label,glyph]) => paletteItem(glyph,label,'',`nav`,key,'Ir para'));
  const create = quickActions().filter(a => match(a[0])).map(([label,action,glyph]) => paletteItem(glyph,label,'',action,'','Ação'));
  const results = (found || []).map(item => paletteItem({Clientes:'user',Processos:'folder',Documentos:'document',Agenda:'calendar',
    Oportunidades:'userPlus',Contratos:'contract'}[item.category] || 'search', item.label, item.description, item.action, item.id, item.category));
  const block = (title, items) => items.length ? `<div class="palette-group" role="presentation">${title}</div>${items.join('')}` : '';
  paletteList.innerHTML = block('No ERP', results) + block('Ir para', modules.slice(0, term ? 6 : 12)) + block('Criar', create)
    || `<p class="palette-empty">${term.length >= 2 && found === null ? 'Buscando…' : 'Nada encontrado para essa busca.'}</p>`;
  paletteIndex = 0;
  selectPalette(0);
}
function selectPalette(delta) {
  const items = [...paletteList.querySelectorAll('.palette-item')];
  if (!items.length) return;
  paletteIndex = (paletteIndex + delta + items.length) % items.length;
  items.forEach((item, i) => { item.id = 'palette-' + i; item.setAttribute('aria-selected', String(i === paletteIndex)); });
  items[paletteIndex].scrollIntoView({block:'nearest'});
  paletteInput.setAttribute('aria-activedescendant', items[paletteIndex].id);
}
paletteInput.addEventListener('input', () => {
  clearTimeout(paletteTimer);
  const query = paletteInput.value.trim();
  if (query.length < 2) return paintPalette([]);
  paintPalette(null);
  const seq = ++paletteSeq;
  paletteTimer = setTimeout(async () => {
    const result = await api('/api/search?' + new URLSearchParams({q:query,category:'Todos',page:0})).catch(() => ({items:[]}));
    if (seq === paletteSeq && palette.open) paintPalette(result.items);
  }, 220);
});
paletteInput.addEventListener('keydown', event => {
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault();
    selectPalette(event.key === 'ArrowDown' ? 1 : -1);
  } else if (event.key === 'Enter') {
    event.preventDefault();
    paletteList.querySelector('[aria-selected="true"]')?.click();
  }
});
palette.addEventListener('click', event => {
  if (event.target === palette) palette.close();
  if (event.target.closest('.palette-item')) palette.close();
});
function openPalette() {
  if (!document.querySelector('.layout')) return;
  if (dialog.open) dialog.close();
  cancelSoftClose(palette);
  paletteInput.value = '';
  paintPalette([]);
  if (!palette.open) palette.showModal();
  paletteInput.focus();
}
document.addEventListener('keydown', event => {
  const typing = event.target.closest?.('input, textarea, select, [contenteditable]');
  if ((event.key === 'k' || event.key === 'K') && (event.metaKey || event.ctrlKey)) {
    event.preventDefault();
    palette.open ? palette.close() : openPalette();
  } else if (event.key === '/' && !typing && !dialog.open && !palette.open) {
    event.preventDefault();
    openPalette();
  }
});

const actions = {
  'conflict-refresh': async () => {
    await refresh();
    dialog.close();
    notify('Versão atual carregada.');
  },
  inbox: () => openInbox(),
  'case-history': id => openInbox(id),
  'inbox-filter': () => openInbox(0,!inboxState.unread),
  'inbox-first': () => openInbox(inboxState.history,inboxState.unread),
  'inbox-next': () => openInbox(inboxState.history,inboxState.unread,inboxState.items.at(-1).id),
  'inbox-settings': preferences,
  'inbox-read': async id => {
    await markInbox(id);
    await openInbox(0,inboxState.unread,inboxState.before);
  },
  'inbox-all': async () => {
    await markInbox(inboxState.items[0].id,true);
    await openInbox(0,inboxState.unread);
  },
  'inbox-open': async id => {
    const item=inboxState.items.find(row=>row.id===id);
    if (item.case_id) await actions['open-case'](item.case_id);
    else if (item.invoice_id) {
      const result=await api('/api/work?view=finance&invoiceId='+item.invoice_id);
      if (!result.invoices.length) throw new Error('Parcela não encontrada.');
      state.selectedInvoice=result.invoices[0];
      await invoiceDialog(item.invoice_id);
    } else if (item.contract_id) await actions['search-contract'](item.contract_id);
    else await actions.nav(0,'notices');
    if (!item.read_at) await markInbox(id);
  },
  'list-page': async page => {
    state.listPage = page;
    await refresh();
    window.scrollTo(0,0);
  },
  'list-clear': async () => {
    state.filters = {};
    state.listPage = 1;
    await refresh();
  },
  'notice-page': async page => {
    state.noticePage = page;
    await refresh();
  },
  search: () => searchDialog(),
  palette: () => openPalette(),
  'timer-start': caseId => formDialog('Iniciar cronômetro',
    optionalSelect('caseId','Processo',caseOptions(),caseId || '','Sem processo (só cliente)')
      + optionalSelect('clientId','Cliente (quando não há processo)',clientOptions(),'','Selecione')
      + input('description','O que está fazendo',{optional:true}),
    async (_, v) => {
      await post('/api/horas/cronometro',{caseId:v.caseId ? Number(v.caseId) : null,clientId:v.clientId ? Number(v.clientId) : null,
        description:v.description});
      notify('Cronômetro iniciado. Ele aparece no topo da tela.');
    },'Iniciar'),
  'timer-stop': () => {
    const t = state.work.running_timer || state.hours?.running;
    formDialog('Parar cronômetro',`<p>Tempo: <strong data-timer="${e(t.started_at)}">${elapsed(t.started_at)}</strong> ·
      ${e(t.case_title || t.client)}</p>` + textarea('description','Atividade realizada',t.description,true) + checkbox('billable','Cobrar do cliente',true),
      async (data, v) => {
        const result = await post('/api/horas/cronometro/parar',{description:v.description,billable:data.has('billable')},'PUT');
        notify('Lançadas ' + duration(result.minutes) + '.');
      },'Parar e lançar');
  },
  'timer-discard': () => formDialog('Descartar cronômetro','<p>O tempo do cronômetro atual não será lançado.</p>',
    () => api('/api/horas/cronometro',{method:'DELETE'}),'Descartar'),
  'hours-new': () => hoursForm(),
  'hours-case': caseId => hoursForm({}, caseId),
  'hours-edit': id => hoursForm(state.hours.entries.find(t => t.id === id)),
  'hours-remove': id => {
    const t = state.hours.entries.find(item => item.id === id);
    return formDialog('Remover lançamento',`<p>O lançamento de <strong>${t ? Math.floor(t.minutes / 60) + 'h' + String(t.minutes % 60).padStart(2,'0') : ''}</strong>
      ${t ? 'de ' + date(t.work_date) + (t.client ? ' · ' + e(t.client) : '') : ''} será apagado.</p>`,
    () => api('/api/horas/' + id,{method:'DELETE'}),'Remover');
  },
  'hours-period': async () => {
    state.hoursPeriod = {de:document.querySelector('#hours-from').value, ate:document.querySelector('#hours-until').value};
    await refresh();
  },
  'hours-bill': clientId => {
    const c = state.hours.unbilled.find(row => row.client_id === clientId);
    formDialog('Faturar horas',`<p>${e(c.client)}: ${duration(Number(c.minutes))} a faturar, ${currency(c.amount)}.</p>
      <p class="meta">Cria um contrato de horas já aprovado, com uma parcela no financeiro.</p>`
      + dateInput('until','Incluir horas até',today()) + dateInput('dueOn','Vencimento da cobrança'),
      async (_, v) => {
        const result = await post('/api/horas/faturar',{clientId, until:v.until, dueOn:v.dueOn});
        notify('Parcela de ' + currency(result.total) + ' criada no financeiro.');
      },'Gerar cobrança');
  },
  'team-rate': id => {
    const a = state.work.team.find(row => row.id === id);
    formDialog('Valor da hora',`<p>${e(a.name)}. Usado no controle de horas e no faturamento. Deixe 0 para não definir.</p>`
      + input('rate','Valor da hora (R$)',{type:'number',value:a.hourly_rate || '',extra:'min="0" step="0.01"'}),
      (_, v) => post('/api/horas/valor-hora/' + id,{rate:v.rate === '' ? null : Number(v.rate)},'PUT'));
  },
  'search-contract': async id => {
    const result = await api('/api/work?view=contracts&contractId=' + id);
    state.selectedContract = result.contracts[0];
    if (!state.selectedContract) throw new Error('Contrato não encontrado.');
    await actions['contract-detail'](id);
  },
  more: async () => moreMenu(),
  nav: async (_, key) => {
    if (dialog.open) dialog.close();
    state.listPage = 1;
    state.filters = {};
    state.view = key;
    window.scrollTo(0,0);
    await refresh();
    app.querySelector('main h1')?.setAttribute('tabindex','-1');
    app.querySelector('main h1')?.focus({preventScroll:true});
    window.scrollTo(0,0);
  },
  'open-case': async id => {
    if (dialog.open) dialog.close();
    state.currentCase = {case:{id}};
    state.view = 'case';
    await refresh();
    window.scrollTo(0,0);
  },
  'notices-sync': async () => {
    notify('Buscando intimações no DJEN…');
    await syncNotices(false);
  },
  notice: noticeDialog,
  email: id => {
    const m = state.notices.emails.find(item => item.id === id);
    modal(m.subject || 'E-mail',`<div class="details"><p class="meta">${e(m.sender)} · ${dateTime(m.received_at)}</p>
      <p><strong>${e(m.cnj)}</strong> · ${m.case_id ? e(m.case_title) : 'Sem processo no ERP. Cadastre o processo com este número para os próximos e-mails serem vinculados.'}</p>
      ${m.task_id ? '<p>Tarefa "Conferir e-mail do tribunal" criada na agenda.</p>' : ''}
      <div class="notice-body preline">${e(m.snippet || 'Sem texto.')}</div>
      <div class="actions">${m.case_id ? button('Abrir processo','open-case',m.case_id,'') : ''}</div></div>`);
  },
  datajud: async id => {
    notify('Consultando o DataJud… pode levar até um minuto.');
    try {
      const result = await post(`/api/cases/${id}/datajud`,{});
      notify(result.created ? `${result.created} movimentaç${result.created > 1 ? 'ões novas' : 'ão nova'} do tribunal.` :
        `Nenhuma movimentação nova (${result.total} no DataJud).`);
    } finally {
      await refresh();
    }
  },
  'notice-aware': id => formDialog('Marcar como ciente',
    '<p>A intimação será dada como tratada, sem prazo na agenda. A tarefa de análise será concluída.</p>' + textarea('notes','Observações internas'),
    (_, values) => post(`/api/intimacoes/${id}/tratamento`,{action:'ciente',notes:values.notes},'PUT'),'Confirmar'),
  'notice-discard': id => formDialog('Descartar intimação',
    '<p>Use para publicações que não dizem respeito ao escritório. Ela continua registrada no histórico.</p>' + textarea('notes','Motivo'),
    (_, values) => post(`/api/intimacoes/${id}/tratamento`,{action:'descartar',notes:values.notes},'PUT'),'Descartar'),
  'monitor-new': () => formDialog('Monitorar OAB no DJEN',
    `<p class="muted">O ERP busca as intimações dessa OAB nos horários programados e sempre que a equipe abre o sistema.
      A primeira busca traz as disponibilizadas nos últimos 30 dias (desde ${date(new Date(Date.parse(today()) - 30 * 864e5).toISOString())}).
      Intimações mais antigas precisam ser conferidas no DJEN e lançadas à mão.</p>`
      + select('accountId','Advogado',state.notices.lawyers.map(a => [a.id,a.name]))
      + input('oabNumber','Número da OAB',{extra:'inputmode="numeric" pattern="[0-9]{1,7}" placeholder="123456"'})
      + input('oabUf','UF da OAB',{value:'SP',extra:'maxlength="2" pattern="[A-Za-z]{2}"'}),
    async (_, values) => {
      await post('/api/intimacoes/monitores',{...values,accountId:Number(values.accountId)});
      state.autoSynced = false;
      notify('OAB cadastrada. A primeira busca traz as intimações dos últimos 30 dias.');
    }),
  'monitor-toggle': id => {
    const m = state.notices.monitors.find(item => item.id === id);
    formDialog(m.active ? 'Pausar monitoramento' : 'Reativar monitoramento',`<p>OAB ${e(m.oab_number)}/${e(m.oab_uf)} · ${e(m.lawyer)}</p>`,
      () => post(`/api/intimacoes/monitores/${id}/ativo`,{active:!m.active},'PUT'),'Confirmar');
  },
  'holiday-new': () => formDialog('Novo feriado ou suspensão',dateInput('day','Data') + input('description','Descrição'),
    (_, values) => post('/api/feriados',values)),
  'holiday-remove': (_, day) => {
    const h = state.notices.holidays.find(item => String(item.day).slice(0,10) === day);
    formDialog('Remover feriado ou suspensão', `<p>Remover <strong>${date(day)} · ${e(h?.description || '')}</strong>?</p>
      <p class="meta">Os prazos lançados a partir de agora passam a contar esse dia como útil. Prazos já lançados na agenda não são recalculados.</p>`,
      async () => {
        await api('/api/feriados/' + day,{method:'DELETE'});
        notify('Feriado removido.');
      }, 'Remover');
  },
  'case-backup': id => {
    const c = state.currentCase.case;
    const options = state.currentCase.lawyers.filter(l => l.id !== c.owner_id).map(l => [l.id,l.name]);
    formDialog('Substituto do processo',`<p class="muted">O substituto vê o processo, os prazos e as intimações como o responsável,
      e recebe os mesmos avisos e o resumo diário. Use em férias, licenças ou audiências no mesmo horário.</p>`
      + optionalSelect('backupId','Substituto',options,c.backup_id || '','Nenhum'),
      (_, values) => post('/api/cases/' + id + '/substituto',{revision:c.revision,backupId:values.backupId ? Number(values.backupId) : null},'PUT'));
  },
  'case-new': () => caseForm(false),
  'case-new-cnj': async (_, cnj) => { state.options = await api('/api/work/options'); caseForm(false,{cnj}); },
  'case-edit': () => caseForm(true),
  client: () => clientForm(),
  'client-edit': async id => clientForm((await api('/api/clients/' + id)).client),
  conflict: () => conflictDialog(),
  'template-pick': id => templatePick(id),
  'template-case': id => templatePick(state.currentCase.case.client_id, id),
  'doc-print': () => {
    const win = window.open('','_blank');
    if (!win) throw new Error('Permita pop-ups para imprimir o documento.');
    win.document.write(documentHtml(state.generated.title, generatedText()));
    win.document.close();
    win.focus();
    setTimeout(() => win.print(), 300);
  },
  'doc-word': () => {
    const link = document.createElement('a');
    link.href = URL.createObjectURL(wordBlob());
    link.download = fileName(state.generated.title);
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 5000);
  },
  'doc-save': async id => {
    const data = new FormData();
    data.append('file', new File([wordBlob()], fileName(state.generated.title), {type:'application/msword'}));
    await api(`/api/cases/${id}/documents`,{method:'POST',body:data});
    dialog.close();
    await refresh();
    notify('Documento salvo no processo (privado).');
  },
  'template-edit': id => {
    const t = state.templates.templates.find(item => item.id === id) || {};
    formDialog(id ? 'Editar modelo' : 'Novo modelo',input('name','Nome do modelo',{value:t.name})
      + `<label>Texto (a 1ª linha é o título)<textarea class="document-text" name="body" required>${e(t.body || '')}</textarea></label>`,
      (_, values) => post('/api/modelos' + (id ? '/' + id : ''),values,id ? 'PUT' : 'POST'));
  },
  'template-remove': id => formDialog('Remover modelo','<p>O modelo deixa de aparecer na lista. Documentos já gerados não são afetados.</p>',
    () => api('/api/modelos/' + id,{method:'DELETE'}),'Remover'),
  'office-edit': () => {
    const o = state.templates.office;
    formDialog('Dados do escritório',input('name','Nome',{value:o.name}) + input('document','CNPJ',{value:o.document,optional:true})
      + input('address','Endereço (rua, número, bairro)',{value:o.address,optional:true}) + input('city','Cidade',{value:o.city,optional:true})
      + input('state','UF',{value:o.state,optional:true,extra:'maxlength="2"'}) + input('email','E-mail',{value:o.email,optional:true})
      + input('phone','Telefone',{value:o.phone,optional:true}),
      (_, values) => post('/api/escritorio',values,'PUT'));
  },
  'party-new': id => {
    formDialog('Adicionar parte ao processo',
      input('name','Nome completo ou razão social') + input('document','CPF ou CNPJ',{optional:true,extra:'inputmode="numeric"'})
        + select('kind','Participação',['Parte contrária','Terceiro interessado','Litisconsorte','Testemunha','Outro'],'Parte contrária')
        + input('lawyer','Advogado da parte (nome e OAB)',{optional:true}),
      async (_, values) => {
        const result = await post(`/api/cases/${id}/parties`,values);
        if (result.conflicts.length) {
          setTimeout(() => modal('Possível conflito de interesses',`<div class="details"><div class="panel alert-panel">
            <p>A parte contrária tem o mesmo nome ou documento de cliente(s) do escritório. Revise antes de seguir.</p></div>
            ${table(['Cliente','CPF/CNPJ',''],result.conflicts.map(c => [e(c.name),e(formatDocument(c.document) || '—'),
              c.id ? button('Abrir ficha','client-profile',c.id) : '<span class="meta">Na carteira de outro advogado: consulte a administração.</span>']))}</div>`), 50);
        }
      });
  },
  'party-remove': id => {
    const p = (state.currentCase?.parties || []).find(item => item.id === id);
    formDialog('Remover parte', `<p>Remover <strong>${e(p?.name || 'esta parte')}</strong> do processo? Ela deixa de entrar no controle de conflito de interesses.</p>`,
      async () => {
        await api('/api/parties/' + id,{method:'DELETE'});
        notify('Parte removida.');
      }, 'Remover');
  },
  invite: async id => {
    const invite = await post('/api/clients/' + id + '/invite',{});
    modal('Convite para o portal',`<div class="form-grid"><p>Compartilhe este link com o cliente. O convite pode ser usado uma vez e expira em 48 horas.</p>
      <label>Link do convite<input id="invite-link" readonly value="${e(invite.url)}"></label>
      <div class="actions">${button('Copiar convite','copy','','')}${inviteWhatsapp(id, invite.url)}</div></div>`);
  },
  copy: async () => {
    const field = document.querySelector('#invite-link');
    field.select();
    if (navigator.clipboard) {
      try {
        await navigator.clipboard.writeText(field.value);
        notify('Convite copiado.');
        return;
      } catch {}
    }
    notify('Use o comando de copiar do navegador.');
  },
  revoke: id => formDialog('Revogar acesso ao portal','<p>O cliente precisará de um novo convite para voltar a entrar.</p>',
    () => post('/api/clients/' + id + '/revoke',{},'PUT'),'Revogar acesso'),
  task: id => taskForm({}, id || ''),
  'task-edit': id => taskForm([...state.work.tasks, ...(state.currentCase?.tasks || [])].find(t => t.id === id)),
  'task-open': id => {
    const t = [...state.work.tasks, ...(state.currentCase?.tasks || [])].find(item => item.id === id);
    modal(t.title,`<div class="details"><div class="actions">${tag(t.kind,t.kind === 'Prazo' ? 'warn' : '')}
      ${t.completed_at ? tag('Concluído','good') : t.due_on < today() ? tag('Vencido','bad') : tag('Pendente')}</div>
      <p><strong>${date(t.due_on)}${hour(t) ? ' às ' + hour(t) : ''}</strong>${t.location ? ' · ' + e(t.location) : ''}</p>
      <p class="meta">${e(t.case_title || '')}</p>
      ${t.completed_at ? `<p class="meta">Concluído em ${date(t.completed_at)}${t.completed_by_name ? ' por ' + e(t.completed_by_name) : ''}.</p>` : ''}
      <div class="actions">${t.completed_at ? button('Reabrir','reopen',t.id) : button('Concluir','complete',t.id,'')}${button('Editar / remarcar','task-edit',t.id)}
        ${button('Abrir processo','open-case',t.case_id)}</div></div>`);
  },
  'agenda-done': () => {
    state.agendaDone = !state.agendaDone;
    renderWork();
  },
  'agenda-day': (_, day) => {
    const list = state.work.tasks.filter(t => String(t.due_on).slice(0,10) === day && (state.agendaDone || !t.completed_at));
    modal('Compromissos de ' + date(day), taskTable(list));
  },
  'agenda-mode': async () => {
    state.agendaMode = state.agendaMode === 'list' ? 'calendar' : 'list';
    await refresh();
  },
  'agenda-month': async offset => {
    const [year, number] = (state.agendaMonth || today().slice(0,7)).split('-').map(Number);
    const target = offset === 0 ? new Date(today() + 'T12:00:00Z') : new Date(Date.UTC(year, number - 1 + offset, 1));
    state.agendaMonth = target.toISOString().slice(0,7);
    await refresh();
  },
  // Um toque conclui; o aviso traz "Desfazer" por alguns segundos (sem janela de confirmação).
  complete: async id => {
    if (dialog.open) dialog.close();
    const t = [...state.work.tasks, ...(state.currentCase?.tasks || [])].find(item => item.id === id);
    await post('/api/tasks/' + id + '/complete?revision=' + t.revision,{},'PUT');
    state.undoTask={id,revision:t.revision+1};
    await refresh();
    notify(`Concluído: ${t.title}.`, {name:'reopen', id, label:'Desfazer'});
  },
  'bulk-complete': async () => {
    const ids = [...document.querySelectorAll('.task-pick:checked')].map(box => Number(box.value));
    const known = [...state.work.tasks, ...(state.currentCase?.tasks || [])];
    const done = [];
    for (const id of ids) {
      const t = known.find(item => item.id === id);
      if (!t) continue;
      try { await post('/api/tasks/' + id + '/complete?revision=' + t.revision,{},'PUT'); done.push({id,revision:t.revision+1}); }
      catch (error) { notify(error.message); }
    }
    state.undoBulk = done;
    await refresh();
    notify(`${done.length} ${done.length === 1 ? 'compromisso concluído' : 'compromissos concluídos'}.`, {name:'bulk-reopen', id:'', label:'Desfazer'});
  },
  'bulk-reopen': async () => {
    for (const t of state.undoBulk || []) await post('/api/tasks/' + t.id + '/reopen?revision=' + t.revision,{},'PUT').catch(() => {});
    state.undoBulk = null;
    await refresh();
    notify('Conclusões desfeitas.');
  },
  'bulk-clear': () => { document.querySelectorAll('.task-pick:checked').forEach(box => box.checked = false); paintBulk(); },
  'toggle-mine': async () => {
    state.mine = !state.mine;
    localStorage.setItem('erp.mine', state.mine ? '1' : '');
    await refresh();
  },
  'agenda-late': async () => {
    state.view = 'agenda'; state.agendaMode = 'list'; state.listPage = 1;
    state.filters = {pending:true};
    window.scrollTo(0,0);
    await refresh();
  },
  reopen: async id => {
    if (dialog.open) dialog.close();
    const task = [...state.work.tasks,...(state.currentCase?.tasks || [])].find(row=>row.id===id);
    const version = task?.completed_at ? task.revision : state.undoTask?.id===id ? state.undoTask.revision : task?.revision;
    await post('/api/tasks/' + id + '/reopen?revision=' + version,{},'PUT');
    state.undoTask=null;
    await refresh();
    notify('Compromisso reaberto.');
  },
  update: id => formDialog('Registrar andamento',textarea('description','Andamento','',true)
      + checkbox('shared','Compartilhar este andamento no portal'),
    (data, values) => post('/api/cases/' + id + '/updates',{...values,shared:data.has('shared')})),
  upload: id => formDialog('Anexar documento',input('file','Arquivo',{type:'file'})
      + checkbox('shared','Compartilhar arquivo no portal'),
    data => api('/api/cases/' + id + '/documents',{method:'POST',body:data})),
  version: id => formDialog('Anexar nova versão',
    '<p class="muted">Revise e compartilhe novamente após atualizar o documento.</p>' + input('file','Arquivo',{type:'file'}),
    data => api('/api/documents/' + id + '/versions',{method:'POST',body:data})),
  sharing: async id => {
    const doc = state.currentCase.documents.find(d => d.id === id);
    await post('/api/documents/' + id + '/sharing',{shared:!doc.shared},'PUT');
    await refresh();
    notify(doc.shared ? 'Acesso ao arquivo revogado.' : 'Arquivo liberado para o portal.');
  },
  contract: () => {
    const associatedCase = role('ADMIN')
      ? '<label>Processo vinculado <select name="caseId"></select></label>' : '';
    formDialog('Novo contrato de honorários',
      select('clientId','Cliente',clientOptions()) + associatedCase
        + input('description','Descrição do contrato') + amountField('total','Valor total')
        + input('installments','Número de parcelas',{type:'number',value:1,extra:'min="1" max="60"'})
        + dateInput('firstDue','Primeiro vencimento'),
      (_, values) => post('/api/contracts',{...values,clientId:Number(values.clientId),
        caseId:values.caseId ? Number(values.caseId) : null,installments:Number(values.installments)}));
    const client = content.querySelector('[name=clientId]');
    const linkedCase = content.querySelector('[name=caseId]');
    if (linkedCase) {
      const updateOptions = () => {
        linkedCase.replaceChildren(new Option('Sem vínculo',''),...state.options.cases
          .filter(item => item.client_id === Number(client.value)).map(item => new Option(item.title,item.id)));
      };
      client.addEventListener('change',updateOptions);
      updateOptions();
    }
  },
  'contract-detail': async id => {
    const choice = state.work.contracts.find(c => c.id === id) || state.selectedContract;
    const signatures = await api('/api/assinaturas?contractId=' + id).catch(() => []);
    const esign = state.integrations?.zapsign?.configured && role('ADMIN') && ['Rascunho','Aguardando assinatura'].includes(choice.status)
      && !signatures.some(r => r.status === 'Enviado') ? button('Enviar para assinatura eletrônica','esign-contract',id,'secondary') : '';
    const action = choice.status === 'Rascunho' ? button('Marcar para assinatura','contract-send',id,'') :
      choice.status === 'Aguardando assinatura' ? button('Registrar assinatura externa','contract-sign',id,'') :
      choice.status === 'Assinado' && role('ADMIN') ? button('Aprovar e gerar parcelas','contract-activate',id,'') :
      choice.status === 'Ativo' && role('ADMIN') ? button(choice.portal_visible ? 'Retirar do portal' : 'Liberar no portal','contract-publish',id,'') : '';
    const charges = choice.status === 'Ativo' && state.integrations?.asaas?.configured ? button('Gerar boletos e Pix das parcelas','contract-charges',id,'secondary') : '';
    // Etapas do contrato em linha: o que já passou, onde está e o que falta.
    const steps = ['Rascunho','Aguardando assinatura','Assinado','Ativo'];
    const at = steps.indexOf(choice.status);
    const field = (label, value, cls = '') => `<div class="${cls}"><dt>${e(label)}</dt><dd>${value}</dd></div>`;
    const tone = choice.status === 'Ativo' ? 'good' : choice.status === 'Assinado' ? 'info' : at >= 0 ? 'warn' : '';
    modal(choice.description,`<dl class="autuacao">
        ${field('Cliente', e(choice.client))}${field('Valor total', currency(choice.total))}
        ${field('Parcelas', choice.installment_count ? `${count.format(choice.installment_count)}× de ${currency(Number(choice.total) / Number(choice.installment_count))}`
          + (choice.first_due ? `<div class="meta">1º vencimento ${date(choice.first_due)}</div>` : '') : '—')}
        ${field('Situação', tag(choice.status, tone))}
        ${field('Assinatura', choice.signed_on ? date(choice.signed_on) + (choice.signature_reference ? `<div class="meta">${e(choice.signature_reference)}</div>` : '') : '—')}
      </dl>
      ${at >= 0 ? `<ol class="stages">${steps.map((step, i) => `<li class="${i < at ? 'done' : i === at ? 'now' : ''}"${i === at ? ' aria-current="step"' : ''}>${e(step)}</li>`).join('')}</ol>` : ''}
      ${signatures.length ? panel('Assinatura eletrônica',signatureTable(signatures)) : ''}
      ${action || charges || esign || choice.has_signed_pdf ? `<div class="actions dialog-foot">
        ${choice.has_signed_pdf ? `<a class="button secondary" href="${route('/api/contracts/' + id + '/contrato-assinado')}">Baixar contrato assinado (PDF)</a>` : ''}
        ${charges}${esign}${action}</div>` : ''}`);
  },
  'contract-send': id => formDialog('Marcar contrato para assinatura','<p>Registre aqui a etapa. A assinatura é realizada fora do ERP.</p>',
    () => post('/api/contracts/' + id + '/send',{},'PUT'),'Confirmar etapa',() => { state.selectedContract = null; return actions['search-contract'](id); }),
  'contract-sign': id => formDialog('Registrar assinatura externa',
    dateInput('signedOn','Data da assinatura') + input('reference','Referência do documento assinado'),
    (_, values) => post('/api/contracts/' + id + '/signature',values,'PUT'),'Salvar',() => { state.selectedContract = null; return actions['search-contract'](id); }),
  'contract-activate': id => formDialog('Ativar contrato','<p>A aprovação cria as parcelas no financeiro na mesma operação.</p>',
    () => post('/api/contracts/' + id + '/activate',{},'PUT'),'Aprovar e gerar parcelas',() => { state.selectedContract = null; return actions['search-contract'](id); }),
  'contract-publish': id => {
    const c = state.work.contracts.find(item => item.id === id) || state.selectedContract;
    formDialog(c.portal_visible ? 'Retirar do portal' : 'Liberar no portal',
      '<p>O cliente terá acesso ao resumo deste contrato conforme a liberação.</p>',
      () => post('/api/contracts/' + id + '/publication',{visible:!c.portal_visible},'PUT'),'Confirmar');
  },
  invoice: invoiceDialog,
  protocol: () => {
    const c = state.currentCase.case;
    const [system, url] = courtPortal(c.cnj);
    const pdfs = state.currentCase.documents.filter(d => /\.pdf$/i.test(d.name));
    modal('Protocolar no tribunal',`<div class="details"><p><strong>${e(c.cnj)}</strong> · ${e(system)}</p>
      <ol class="steps-list"><li>Gere a peça pelo modelo e use <strong>Salvar como PDF no processo</strong>, ou anexe o PDF pronto.</li>
      <li>Assine com <strong>Assinar com certificado</strong> (A1). Com token A3, assine no próprio portal.</li>
      <li>Baixe o PDF, abra o portal do tribunal, informe o número do processo (já copiado) e anexe a peça.</li>
      <li>Depois do protocolo, registre o andamento e lance o próximo prazo.</li></ol>
      ${pdfs.length ? table(['PDFs do processo','Versão',''],pdfs.map(d => [e(d.name),e(d.version),download(d.id)])) : '<p class="meta">Nenhum PDF neste processo ainda.</p>'}
      <div class="actions"><a class="button" href="${e(url)}" target="_blank" rel="noopener noreferrer" data-copy="${e(c.cnj)}">Abrir ${e(system)} ↗</a>
      ${button('Copiar número do processo','copy-cnj',c.id)}</div>
      <p class="meta">O protocolo é feito no portal do tribunal: PJe, e-SAJ e eproc não oferecem API aberta para protocolar por outro sistema.</p></div>`);
    navigator.clipboard?.writeText(c.cnj).catch(() => {});
  },
  'copy-cnj': async () => {
    await navigator.clipboard.writeText(state.currentCase.case.cnj);
    notify('Número do processo copiado.');
  },
  'doc-pdf': caseId => {
    const g = state.generated;
    const text = generatedText();
    return post('/api/cases/' + caseId + '/pdf',{title:g.title, text}).then(async () => {
      dialog.close();
      notify('PDF salvo no processo. Use "Assinar com certificado" para assinar.');
      await refresh();
    });
  },
  'doc-a1': id => {
    const d = state.currentCase.documents.find(item => item.id === id);
    modal('Assinar com certificado digital',`<form class="form-grid"><p>${e(d.name)}. A assinatura ICP-Brasil (PAdES) entra como nova versão do documento.
      O certificado e a senha são usados só nesta assinatura e não ficam guardados no sistema.</p>
      <label>Certificado A1 (.pfx ou .p12)<input type="file" name="certificado" accept=".pfx,.p12" required></label>
      <label>Senha do certificado<input type="password" name="senha" autocomplete="off" required></label>
      ${input('motivo','Motivo',{value:'Petição assinada pelo advogado',optional:true})}
      <p class="form-error" role="alert"></p><div class="actions"><button type="submit">Assinar</button></div></form>`);
    const form = content.querySelector('form');
    bindForm(form, async data => {
      const result = await api('/api/documents/' + id + '/assinar-a1',{method:'POST', body:data});
      form.reset();
      dialog.close();
      notify('Assinado por ' + result.signer + '.');
      await refresh();
    });
  },
  'client-whatsapp': async id => {
    const data = await api('/api/clients/' + id);
    const on = !data.client.whatsapp_optin;
    formDialog(on ? 'Ativar avisos no WhatsApp' : 'Desativar avisos no WhatsApp', on ?
      `<p>Confirme que ${e(data.client.name)} autorizou receber avisos do escritório pelo WhatsApp no número ${e(data.client.phone || '(sem telefone)')}:
       lembrete de audiência, de parcela a vencer e de novidade no processo. A autorização é exigida pela Meta e pela LGPD.</p>` :
      '<p>O cliente deixa de receber avisos automáticos pelo WhatsApp.</p>',
      () => post('/api/clients/' + id + '/whatsapp',{optin:on},'PUT'), on ? 'Cliente autorizou' : 'Desativar');
  },
  'support-whatsapp': id => formDialog('Responder pelo WhatsApp',textarea('text','Mensagem','',true),
    (_, v) => post('/api/support/' + id + '/whatsapp',v),'Enviar pelo WhatsApp'),
  'esign-contract': async id => {
    const c = state.work.contracts.find(item => item.id === id) || state.selectedContract;
    const data = await api('/api/modelos');
    const template = data.templates.find(t => /contrato/i.test(t.name)) || data.templates[0];
    const result = await post(`/api/modelos/${template.id}/gerar`,{clientId:c.client_id, caseId:c.case_id || null, contractId:id});
    documentDialog({...result, contractId:id, title:c.description + ' - ' + c.client});
  },
  'doc-esign': () => {
    const g = state.generated;
    const text = generatedText();
    formDialog('Enviar para assinatura eletrônica',`<p>O documento vira PDF e vai pela ZapSign para o cliente assinar pelo celular
      ou computador${g.contractId ? '' : ' (fica salvo no processo, e a versão assinada entra como nova versão)'}. O cliente recebe o link por e-mail;
      você também pode copiar o link e mandar pelo WhatsApp.</p>` + checkbox('includeMe','Incluir também a minha assinatura',true),
      async data => {
        const r = await post('/api/assinaturas',{title:g.title, text, includeMe:data.has('includeMe'),
          contractId:g.contractId || null, caseId:g.contractId ? null : g.caseId});
        notify('Enviado para assinatura: ' + JSON.parse(r.signers).map(s => s.name).join(', ') + '.');
      },'Enviar');
  },
  'esign-refresh': async id => {
    const r = await post('/api/assinaturas/' + id + '/atualizar',{});
    if (dialog.open) dialog.close();
    notify('Situação da assinatura: ' + r.status + '.');
    await refresh();
  },
  'copy-link': async (_, url) => {
    await navigator.clipboard.writeText(url);
    notify('Link de assinatura copiado.');
  },
  'charge-create': async id => {
    await post('/api/invoices/' + id + '/cobranca',{});
    state.work = await loadWork();
    await invoiceDialog(id);
    notify('Cobrança gerada. O cliente já vê o link no portal.');
  },
  'charge-cancel': id => formDialog('Cancelar cobrança','<p>O boleto e o Pix desta parcela serão cancelados no Asaas.</p>',
    () => api('/api/invoices/' + id + '/cobranca',{method:'DELETE'}),'Cancelar cobrança'),
  'copy-pix': async () => {
    await navigator.clipboard.writeText(content.querySelector('.pix textarea').value);
    notify('Código Pix copiado.');
  },
  'note-issue': id => formDialog('Emitir nota fiscal',`<p>A nota de serviço (NFS-e) será emitida pelo Asaas com o valor da parcela,
    em nome do cliente. A prefeitura pode levar alguns minutos para autorizar.</p>`,
    () => post('/api/invoices/' + id + '/nota',{}),'Emitir nota'),
  'contract-charges': id => formDialog('Gerar boletos e Pix','<p>Cria no Asaas uma cobrança para cada parcela em aberto deste contrato.</p>',
    async () => notify((await post('/api/contracts/' + id + '/cobrancas',{})).created + ' cobrança(s) gerada(s).'),'Gerar cobranças'),
  receipt: id => {
    const invoice = currentInvoice(id);
    const balance = (Number(invoice.amount) - Number(invoice.paid)).toFixed(2);
    formDialog('Registrar recebimento',
      `<p><strong>${e(invoice.client)}</strong> · ${e(invoice.description)} · Parcela ${invoice.installment}</p>
       <p>Vencimento em ${date(invoice.due_on)}. Saldo de ${currency(balance)}. Para baixa parcial, ajuste o valor.</p>`
      + input('amount','Valor recebido',{type:'number',value:balance,extra:`min="0.01" max="${balance}" step="0.01"`})
      + select('method','Forma de pagamento',['Pix','Boleto','Transferência','Dinheiro','Cartão']) + dateInput('paidOn','Data do recebimento',today()),
      (_, values) => post('/api/invoices/' + id + '/receipts',values),'Registrar baixa');
  },
  reverse: id => {
    const r = (state.invoiceReceipts || []).find(item => item.id === id);
    return formDialog('Estornar recebimento',(r ? `<p>Estornar o recebimento de <strong>${currency(r.amount)}</strong> (${e(r.method)},
      ${date(r.paid_on)})? A parcela volta a ficar em aberto nesse valor.</p>` : '') + input('reason','Justificativa'),
    (_, values) => post('/api/receipts/' + id + '/reverse',values,'PUT'),'Estornar');
  },
  'payment-link': id => formDialog('Link de cobrança',
    '<p class="muted">Use o link HTTPS emitido pelo banco ou provedor. O portal mostra esse link enquanto a parcela não tiver baixa.</p>'
      + input('url','Link',{type:'url',optional:true,value:currentInvoice(id).payment_url}),
    (_, values) => post('/api/invoices/' + id + '/link',values,'PUT')),
  expense: () => formDialog('Nova despesa',input('description','Descrição')
      + select('category','Categoria',['Operacional','Custa processual','Repasse'])
      + amountField('amount','Valor') + dateInput('dueOn','Vencimento'),
    (_, values) => post('/api/expenses',values)),
  'expense-pay': id => formDialog('Registrar pagamento da despesa',dateInput('paidOn','Data do pagamento',today()),
    (_, values) => post('/api/expenses/' + id + '/pay',values,'PUT')),
  team: () => formDialog('Novo usuário da equipe',
    input('name','Nome') + input('email','E-mail',{type:'email'}) +
    select('role','Perfil',Object.entries(roles).filter(([key]) => key !== 'CLIENTE')) +
    input('password','Senha inicial',{type:'password',extra:'minlength="12" autocomplete="new-password"'}),
    (_, values) => post('/api/team',values)),
  account: () => accountDialog(),
  forgot: () => forgotPassword(),
  'password-change': () => formDialog('Trocar senha',input('current','Senha atual',{type:'password',extra:'autocomplete="current-password"'})
    + input('password','Nova senha (mínimo 12 caracteres)',{type:'password',extra:'minlength="12" autocomplete="new-password"'})
    + input('confirm','Repita a nova senha',{type:'password',extra:'minlength="12" autocomplete="new-password"'}),
    async (_, values) => {
      if (values.password !== values.confirm) throw new Error('As senhas não são iguais.');
      await post('/api/conta/senha',{current:values.current,password:values.password},'PUT');
      setTimeout(() => location.reload(), 600);
    }),
  'totp-on': async () => {
    const setup = await post('/api/conta/2fa/inicio',{});
    formDialog('Ativar verificação em duas etapas',`<ol class="stages">
      <li>Instale no celular um aplicativo autenticador (Google Authenticator, Microsoft Authenticator ou Authy).</li>
      <li>No aplicativo, toque em adicionar conta e leia o QR code:</li></ol>
      <img class="qr" src="${setup.qr}" alt="QR code para o aplicativo autenticador">
      <p class="muted">Sem câmera? Digite a chave: <code>${e(setup.secret)}</code></p>
      <ol class="steps" start="3"><li>Digite o código de 6 dígitos que aparece no aplicativo:</li></ol>`
      + input('code','Código',{extra:'inputmode="numeric" autocomplete="one-time-code" maxlength="6" pattern="[0-9]{6}"'})
      + input('password','Sua senha atual',{type:'password',extra:'autocomplete="current-password"'}),
      (_, values) => post('/api/conta/2fa/ativar',values),'Ativar');
  },
  'totp-off': () => formDialog('Desativar verificação em duas etapas','<p>Confirme com a sua senha.</p>'
    + input('password','Senha',{type:'password',extra:'autocomplete="current-password"'}),
    (_, values) => post('/api/conta/2fa/desativar',values),'Desativar'),
  'team-unlock': id => formDialog('Desbloquear acesso',`<p>${e(state.work.team.find(a => a.id === id).name)} poderá tentar entrar de novo.</p>`,
    () => post('/api/team/' + id + '/desbloquear',{},'PUT'),'Desbloquear'),
  'team-2fa': id => formDialog('Redefinir verificação em duas etapas',`<p>Use quando a pessoa perdeu o celular.
    ${e(state.work.team.find(a => a.id === id).name)} volta a entrar só com a senha e pode ativar de novo em Minha conta.</p>`,
    () => post('/api/team/' + id + '/2fa-reset',{},'PUT'),'Redefinir'),
  'team-toggle': id => {
    const person = state.work.team.find(a => a.id === id);
    const heirs = state.work.team.filter(a => a.id !== id && a.enabled && ['ADMIN','JURIDICO'].includes(a.role)).map(a => [a.id,a.name]);
    const legal = ['ADMIN','JURIDICO'].includes(person.role);
    formDialog(person.enabled ? 'Suspender acesso' : 'Reativar acesso',`<p>${e(person.name)}</p>`
      + (person.enabled && legal ? `<p class="muted">Se a pessoa for responsável por processos, prazos ou OABs monitoradas,
        escolha quem assume a carteira. Nada fica sem responsável.</p>` + optionalSelect('transferTo','Transferir carteira para',heirs,'','Não transferir') : ''),
      (_, values) => post('/api/team/' + id + '/enabled',{enabled:!person.enabled,
        transferTo:values.transferTo ? Number(values.transferTo) : null},'PUT'), person.enabled ? 'Suspender' : 'Reativar');
  },
  'team-handover': id => {
    const person = state.work.team.find(a => a.id === id);
    const heirs = state.work.team.filter(a => a.id !== id && a.enabled && ['ADMIN','JURIDICO'].includes(a.role)).map(a => [a.id,a.name]);
    formDialog('Transferir carteira',`<p>Passa de <strong>${e(person.name)}</strong> para a pessoa escolhida todos os processos,
      clientes, oportunidades e OABs monitoradas. Prazos e intimações acompanham os processos.</p>` + select('toId','Nova responsável',heirs),
      async (_, values) => {
        const r = await post('/api/team/' + id + '/transferencia',{toId:Number(values.toId)});
        notify(`Transferidos: ${r.cases} processo(s), ${r.clients} cliente(s), ${r.leads} oportunidade(s) e ${r.monitors} OAB(s).`);
      },'Transferir');
  },
  'lead-new': () => formDialog('Novo interessado',input('name','Nome')
    + input('email','E-mail',{type:'email'}) + input('phone','Telefone',{optional:true})
    + input('source','Origem') + input('area','Área de interesse',{optional:true})
    + textarea('message','Descrição da necessidade'),(_, values) => post('/api/leads',values)),
  'open-lead': async id => {
    const data = await api('/api/leads/' + id);
    state.activeLead = data;
    const l = data.lead;
    modal(l.name,`<div class="details">
      <div class="actions">${tag(l.status)}${e(l.area || l.requested_service)}</div>
      <p class="meta">${e(l.email)} · ${e(l.phone)}</p>
      ${l.message ? `<p class="preline">${e(l.message)}</p>` : ''}
      ${l.notes ? `<p class="preline"><strong>Triagem</strong><br>${e(l.notes)}</p>` : ''}
      <div class="actions">${button('Atualizar triagem','lead-edit',id)}
        ${button('Registrar atendimento','interaction-lead',id)}
        ${l.client_id ? button('Abrir cliente','client-profile',l.client_id) : button('Converter em cliente','lead-convert',id,'')}</div>
      </div>${interactionHistory(data.interactions)}`);
  },
  'lead-edit': id => {
    const lead = state.activeLead.lead;
    const choices = lead.converted_at ? ['Contrato fechado'] : stages.filter(item => item !== 'Contrato fechado');
    const allowedOwners = state.work.team.filter(a => a.enabled && ['ADMIN','JURIDICO'].includes(a.role));
    const owner = role('ADMIN') && allowedOwners.length
      ? select('ownerId','Responsável',allowedOwners.map(a => [a.id,a.name]),lead.owner_id).replace(' required','')
      : '';
    formDialog('Atualizar triagem',select('status','Situação',choices,lead.status) + owner
      + input('nextContactOn','Próximo retorno',{type:'date',value:lead.next_contact_on,optional:true})
      + textarea('notes','Observações de triagem',lead.notes),
      (_, values) => post('/api/leads/' + id,{...values,ownerId:values.ownerId ? Number(values.ownerId) : null,
        nextContactOn:values.nextContactOn || null},'PUT'));
  },
  'lead-convert': id => {
    const matches = state.activeLead.matches;
    const fields = matches.length
      ? '<p>Confira o cadastro que já utiliza este e-mail.</p>' + select('existingClientId','Cliente existente',matches.map(c => [c.id,c.name]))
      : '<p>O cadastro vai reaproveitar os dados e os atendimentos do interessado.</p>';
    formDialog('Converter em cliente',fields,
      (_, values) => post('/api/leads/' + id + '/convert',{existingClientId:values.existingClientId ? Number(values.existingClientId) : null}),
      'Confirmar conversão');
  },
  'interaction-lead': id => interactionDialog('/api/leads/' + id + '/interactions'),
  'interaction-client': id => interactionDialog('/api/clients/' + id + '/interactions'),
  'client-profile': async id => {
    const data = await api('/api/clients/' + id);
    const c = data.client;
    const pf = c.person_type !== 'PJ';
    const facts = [
      [pf ? 'CPF' : 'CNPJ', formatDocument(c.document)], ['RG', c.rg], ['Nascimento', c.birth_date && date(c.birth_date)],
      ['Nacionalidade', c.nationality], ['Estado civil', c.marital_status], ['Profissão', c.profession],
      ['Representante legal', c.representative], ['E-mail', c.email], ['Telefone', c.phone], ['Endereço', address(c)],
      ['Origem', c.source], ['Avisos pelo WhatsApp', c.whatsapp_optin ? 'Autorizados' : '']].filter(([, value]) => value);
    const missing = pf && (!c.document || !c.address_street || !c.marital_status || !c.profession);
    modal(c.name,`<div class="details">
      <dl class="facts">${facts.map(([k,v]) => `<dt>${e(k)}</dt><dd>${e(v)}</dd>`).join('')}</dl>
      ${missing ? '<p class="meta">Complete CPF, endereço, estado civil e profissão para gerar procuração e contrato.</p>' : ''}
      ${c.notes ? `<p class="preline">${e(c.notes)}</p>` : ''}
      <div class="actions">${button('Editar cadastro','client-edit',id,'')}
        ${button(c.whatsapp_optin ? 'Desativar avisos no WhatsApp' : 'Ativar avisos no WhatsApp','client-whatsapp',id)}
        ${role('ADMIN','JURIDICO') ? button('Registrar atendimento','interaction-client',id) + button('Gerar documento','template-pick',id) : ''}</div>
      </div>
      ${role('ADMIN','JURIDICO') ? panel('Processos',table(['Processo','Área','Situação'],data.cases.map(item => [
        button(item.title,'open-case',item.id,'table-link'),e(item.area),tag(item.status,item.status === 'Encerrado' ? 'good' : '')]),'Nenhum processo deste cliente.')) + interactionHistory(data.interactions) : ''}
      ${role('ADMIN','FINANCEIRO') ? panel('Honorários',table(['Parcela','Vencimento','Valor','Situação'],data.invoices.map(i => [
        detail(i.description,i.installment),date(i.due_on),currency(i.amount),dueStatus(i)]))) : ''}`);
  },
  'copy-pix': async id => {
    const invoice = state.portalData?.invoices.find(i => i.id === id);
    await navigator.clipboard.writeText(invoice.pix_payload);
    notify('Código Pix copiado. Cole no app do seu banco, em "Pix copia e cola".');
  },
  'portal-case': id => {
    const box = document.getElementById('caso-' + id);
    if (!box) return;
    box.open = true;
    box.scrollIntoView({behavior: reduceMotion.matches ? 'auto' : 'smooth', block: 'start'});
  },
  // Avisos no celular do cliente: sem conteúdo na tela bloqueada; o detalhe só aparece no portal.
  'portal-push': async () => {
    const registration = await navigator.serviceWorker.getRegistration(route('/portal/'));
    if (!registration) throw new Error('Abra o portal pelo app instalado ou atualize a página e tente de novo.');
    if (await Notification.requestPermission() !== 'granted') throw new Error('Permissão de notificação não concedida.');
    const {key} = await api(inboxPath + '/push');
    const bytes = Uint8Array.from(atob(key.replace(/-/g,'+').replace(/_/g,'/')), c => c.charCodeAt(0));
    const sub = await registration.pushManager.getSubscription()
      || await registration.pushManager.subscribe({userVisibleOnly:true, applicationServerKey:bytes});
    await post(inboxPath + '/push',{endpoint:sub.endpoint,enabled:true},'PUT');
    notify('Pronto: você será avisado de novidades e de parcelas perto do vencimento.');
  },
  'portal-request': () => formDialog('Solicitar atendimento',input('subject','Assunto') + textarea('message','Mensagem','',true),
    (_, values) => post('/api/portal/requests',values),'Enviar solicitação'),
  support: id => {
    const request = state.work.support.find(item => item.id === id);
    const viaWhatsapp = request.whatsapp_at;
    const window24 = viaWhatsapp && Date.now() - new Date(request.whatsapp_at).getTime() < 24 * 3600 * 1000;
    formDialog('Atender solicitação',`<p><strong>${e(request.client)} · ${e(request.subject)}</strong></p>
      <p class="preline">${e(request.message)}</p>
      ${viaWhatsapp ? `<div class="actions">${window24 && state.integrations?.whatsapp?.configured ? button('Responder pelo WhatsApp','support-whatsapp',id,'') :
        '<p class="meta">Veio pelo WhatsApp. Passadas 24 horas da última mensagem, a Meta só permite responder por modelo aprovado: responda por aqui (portal) ou ligue.</p>'}</div>` : ''}`
      + select('status','Situação',['Recebida','Em atendimento','Respondida','Encerrada'],request.status)
      + textarea('reply','Resposta que o cliente verá',request.reply),
      (_, values) => post('/api/support/' + id,values,'PUT'));
  },
  'site-content': () => {
    const site = state.siteContent;
    formDialog('Conteúdo institucional',
      '<p>Campos em branco usam o conteúdo padrão do site. As alterações são publicadas ao salvar.</p>'
        + input('title','Título da página inicial',{value:site.title,optional:true})
        + textarea('introduction','Introdução',site.introduction)
        + textarea('presentation','Apresentação do escritório',site.presentation)
        + input('contactEmail','E-mail público',{type:'email',value:site.contact_email,optional:true})
        + input('openingHours','Horário de atendimento',{value:site.opening_hours,optional:true}),
      (_, values) => post('/api/editorial/site',values,'PUT'),'Publicar alterações');
  },
  article: id => {
    const article = (state.articles || []).find(a => a.id === id) || {};
    formDialog(id ? 'Editar artigo' : 'Novo artigo',input('title','Título',{value:article.title})
      + input('slug','Endereço do artigo (preenchido pelo título)',{value:article.slug,extra:'pattern="[a-z0-9]+(-[a-z0-9]+)*" title="Use só letras minúsculas sem acento, números e hífens. Exemplo: como-funciona-o-inventario"'})
      + textarea('summary','Resumo',article.summary,true) + textarea('body','Conteúdo',article.body,true)
      + checkbox('published','Publicar no feed do site',Boolean(article.published_at)),
      (data, values) => post('/api/editorial/articles' + (id ? '/' + id : ''),
        {...values,published:data.has('published')},id ? 'PUT' : 'POST'));
    // Endereço sugerido a partir do título enquanto a pessoa não edita o campo à mão.
    const form = content.querySelector('form');
    if (!article.slug) {
      let touched = false;
      form.slug.addEventListener('input', () => { touched = true; });
      form.title.addEventListener('input', () => {
        if (!touched) form.slug.value = form.title.value.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase()
          .replace(/[^a-z0-9]+/g,'-').replace(/^-+|-+$/g,'').slice(0,80).replace(/-+$/,'');
      });
    }
  },
  install: async () => {
    if (installPrompt) {
      await installPrompt.prompt();
      installPrompt = null;
      return;
    }
    modal(portal ? 'Instalar o portal' : 'Instalar o ERP',`<p>No Safari do iPhone, toque em Compartilhar e depois em Adicionar à Tela de Início.</p>
      <p>No Chrome ou Edge, abra o menu do navegador e procure por Instalar ou Adicionar à tela inicial.</p>`);
  },
  logout: async () => {
    await api('/logout',{method:'POST'});
    location.reload();
  }
};

// Menu "Mais ações" escapa da tabela rolável: posição fixa calculada a partir do botão, abrindo para cima perto do rodapé.
// Celular: o menu vira uma folha presa embaixo, acima da barra de navegação. Enquanto aberta ela fica direto no <body>,
// para nenhum elemento da página (lista, cartão, animação) mudar a posição dela ou cortá-la.
const sheetBackdrop = Object.assign(document.createElement('div'), {className:'sheet-backdrop'});
function closeSheets() {
  for (const pop of document.querySelectorAll('body > .menu-pop.as-sheet')) {
    const menu = pop._menu;
    if (menu?.isConnected) { menu.removeAttribute('open'); menu.append(pop); } else pop.remove();
  }
  sheetBackdrop.remove();
}
document.addEventListener('toggle', event => {
  const menu = event.target;
  if (!menu.matches?.('details.menu')) return;
  if (!menu.open) { if (menu._pop?.parentElement === document.body) closeSheets(); return; }
  const pop = menu._pop || menu.querySelector('.menu-pop');
  menu._pop = pop;
  if (innerWidth <= 760) {
    closeSheets();
    pop.removeAttribute('style'); pop.classList.add('as-sheet'); pop._menu = menu;
    sheetBackdrop.onclick = closeSheets;
    document.body.append(sheetBackdrop, pop);
    return;
  }
  pop.classList.remove('as-sheet');
  const box = menu.querySelector('summary').getBoundingClientRect();
  pop.style.position = 'fixed';
  // Alinha pela direita do botão; se assim o menu sair pela esquerda, alinha pela esquerda.
  if (box.right - pop.offsetWidth < 8) { pop.style.left = Math.max(8, box.left) + 'px'; pop.style.right = 'auto'; }
  else { pop.style.right = Math.max(8, innerWidth - box.right) + 'px'; pop.style.left = 'auto'; }
  const below = innerHeight - box.bottom;
  if (below < 260 && box.top > below) { pop.style.top = 'auto'; pop.style.bottom = (innerHeight - box.top + 4) + 'px'; }
  else { pop.style.bottom = 'auto'; pop.style.top = (box.bottom + 4) + 'px'; }
}, true);
window.addEventListener('scroll', () => { closeSheets(); document.querySelectorAll('details.menu[open]').forEach(m => m.removeAttribute('open')); }, {passive:true});
document.addEventListener('click', async event => {
  // Escolher uma ação na folha (ou tocar fora dela) fecha a folha.
  if (sheetBackdrop.isConnected && !event.target.closest('body > .menu-pop.as-sheet summary')) {
    const inSheet = event.target.closest('body > .menu-pop.as-sheet');
    if (!inSheet || event.target.closest('[data-action]')) setTimeout(closeSheets);
  }
  for (const menu of document.querySelectorAll('details.menu[open]')) {
    if (menu._pop?.parentElement === document.body) continue;
    // Toque fora, no fundo escurecido (o próprio <details>) ou numa ação fecha o menu.
    if (!menu.contains(event.target) || event.target === menu || event.target.closest('.menu-pop [data-action]')) menu.removeAttribute('open');
  }
  const target = event.target.closest('[data-action]');
  const action = target && actions[target.dataset.action];
  if (!action || target.disabled) return;
  const key = target.dataset.id;
  target.disabled = true;
  try {
    if (['case-new','task','contract','hours-new','hours-case','hours-edit','timer-start','notice'].includes(target.dataset.action)) {
      state.options = await api('/api/work/options');
    }
    await action(Number(key),key);
  } catch (error) {
    if (dialog.open) {
      const problem = content.querySelector('.office-problem') || document.createElement('p');
      problem.className='office-problem';
      problem.setAttribute('role','alert');
      problem.textContent=error.message;
      content.prepend(problem);
      dialog.scrollTop=0;
    } else notify(error.message);
  } finally {
    target.disabled = false;
  }
});

// Barra de ações em lote: aparece quando há compromissos marcados.
const bulkBar = document.createElement('div');
bulkBar.className = 'bulk-bar';
bulkBar.setAttribute('role','region');
bulkBar.setAttribute('aria-label','Ações para os compromissos selecionados');
document.body.append(bulkBar);
function paintBulk() {
  const n = document.querySelectorAll('.task-pick:checked').length;
  bulkBar.classList.toggle('show', n > 0);
  bulkBar.innerHTML = n ? `<span><strong>${n}</strong> ${n === 1 ? 'selecionado' : 'selecionados'}</span>
    ${button('Limpar','bulk-clear','','secondary small-button')}${button(n === 1 ? 'Concluir' : 'Concluir ' + n,'bulk-complete','','small-button')}` : '';
}
document.addEventListener('change', event => { if (event.target.matches('.task-pick')) paintBulk(); });

// Máscaras enquanto digita: CPF/CNPJ, telefone e CEP (só reformatam números; texto livre fica como está).
const masks = {
  document: d => d.length <= 11
    ? d.replace(/(\d{3})(\d)/,'$1.$2').replace(/(\d{3})(\d)/,'$1.$2').replace(/(\d{3})(\d{1,2})$/,'$1-$2')
    : d.slice(0,14).replace(/(\d{2})(\d)/,'$1.$2').replace(/(\d{3})(\d)/,'$1.$2').replace(/(\d{3})(\d)/,'$1/$2').replace(/(\d{4})(\d{1,2})$/,'$1-$2'),
  phone: d => (d = d.slice(0,11)).length > 10 ? d.replace(/(\d{2})(\d{5})(\d{0,4})/,'($1) $2-$3')
    : d.replace(/(\d{2})(\d{0,4})(\d{0,4})/,(_, a, b, c) => `(${a}) ${b}${c ? '-' + c : ''}`),
  addressZip: d => d.slice(0,8).replace(/(\d{5})(\d)/,'$1-$2')
};
document.addEventListener('input', event => {
  const field = event.target;
  const mask = field.matches?.('input') && masks[field.name];
  if (!mask || event.inputType?.startsWith('delete')) return;
  if (!/^[\d\s().\/-]*$/.test(field.value)) return;
  const digits = field.value.replace(/\D/g,'');
  if (digits) field.value = mask(digits);
});

init();
