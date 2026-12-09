const app = document.querySelector('#app');
const dialog = document.querySelector('#dialog');
const content = document.querySelector('#dialog-body');
const notice = document.querySelector('#notice');
const state = {session: {}, view: 'home', work: {}, currentCase: null};
const base = new URL('.',import.meta.url).pathname.replace(/\/$/,'');
const route = path => base + path;
const portal = location.pathname.startsWith(route('/portal/'));
const editorial = location.pathname === route('/editorial');
const invite = new URLSearchParams(location.hash.slice(1)).get('convite');
const logo = `<img class="brand" src="${route('/logo.png')}" alt="Danilo Carreira Advogados">`;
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
const titled = (title, text, action = '') => `<div class="page-title"><div><h1>${e(title)}</h1>
  ${text ? `<p class="muted">${e(text)}</p>` : ''}</div><div class="actions">${action}</div></div>`;
const empty = text => `<p class="empty">${e(text)}</p>`;
const panel = (title, html, action = '') => `<section class="panel"><div class="section-head">
  <h2>${e(title)}</h2>${action}</div>${html}</section>`;
const table = (columns, rows, message = 'Nenhum registro encontrado.') => rows.length
  ? `<div class="table-wrap"><table><thead><tr>${columns.map(label => `<th scope="col">${e(label)}</th>`).join('')}</tr></thead>
     <tbody>${rows.map(row => `<tr>${row.map(cell => `<td>${cell}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`
  : empty(message);
const detail = (main, info) => `<strong>${e(main)}</strong><div class="meta">${e(info)}</div>`;
const metric = (label, value) => `<div class="metric"><span class="meta">${e(label)}</span><strong>${e(value)}</strong></div>`;
const download = id => `<a class="button secondary small-button" href="${route('/api/documents/')}${id}/download">Baixar</a>`;
const dueStatus = invoice => {
  if (Number(invoice.paid) >= Number(invoice.amount)) return tag('Quitada', 'good');
  if (invoice.due_on < today()) return tag('Vencida', 'bad');
  return Number(invoice.paid) > 0 ? tag('Parcial', 'warn') : tag('A vencer');
};

async function api(path, options = {}) {
  const headers = new Headers(options.headers);
  if (options.method && options.method !== 'GET') headers.set('X-XSRF-TOKEN', state.session.csrf);
  if (options.body && typeof options.body === 'string') headers.set('Content-Type', 'application/json');
  const response = await fetch(route(path), {...options, headers, cache:'no-store'});
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.message || (response.status === 401 ? 'Confira o e-mail e a senha.' :
      response.status === 403 ? 'Acesso restrito. Entre novamente se sua sessão expirou.' : 'Não foi possível concluir.'));
  }
  const text = await response.text();
  return text ? JSON.parse(text) : undefined;
}
const post = (path, data, method = 'POST') => api(path, {method, body:JSON.stringify(data)});
let noticeTimer;
function notify(message) {
  notice.textContent = message;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => notice.textContent = '', 6500);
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
const clientOptions = () => state.work.clients.map(c => [c.id, c.name]);
const caseOptions = () => state.work.cases.map(c => [c.id, c.title]);

function modal(title, html) {
  document.querySelector('#dialog-title').textContent = title;
  content.innerHTML = html;
  if (!dialog.open) dialog.showModal();
}
document.querySelector('#close-dialog').onclick = () => dialog.close();

function bindForm(form, callback) {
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
    } finally {
      submit.disabled = false;
    }
  });
}

function formDialog(title, fields, callback, submit = 'Salvar') {
  modal(title, `<form class="form-grid">${fields}<p class="form-error" role="alert"></p>
    <div class="actions"><button type="submit">${e(submit)}</button></div></form>`);
  bindForm(content.querySelector('form'), async data => {
    await callback(data, Object.fromEntries(data));
    dialog.close();
    notify('Alterações salvas.');
    await refresh();
  });
}

async function init() {
  try {
    state.session = await api('/api/session');
    if (!state.session.role || (invite && portal)) return login();
    if (!portal && role('CLIENTE')) return location.assign(route('/portal/'));
    if (!editorial && role('EDITOR')) return location.assign(route('/editorial'));
    await refresh();
  } catch (error) {
    app.innerHTML = `<p class="loading" role="alert">${e(error.message)} <a href="${route('/')}" >Voltar à entrada</a></p>`;
  }
}

function login(prefill = '', activate = Boolean(invite)) {
  const activation = portal && activate && invite;
  const entry = portal ? 'Área do cliente' : editorial ? 'Painel editorial' : 'Gestão do escritório';
  app.innerHTML = `<main class="auth"><section class="auth-brand">${logo}<div>
    <h1>${entry}</h1><p>${portal ? 'Processos, documentos e pagamentos em um só lugar.' :
      'Danilo Carreira Advogados · Botucatu, SP'}</p></div></section>
    <section class="auth-main"><div class="auth-form"><h2>${activation ? 'Ative seu acesso' : 'Entre na sua conta'}</h2>
    <form>${activation ? '<p class="muted">Crie uma senha com pelo menos 12 caracteres.</p>' :
      input('username',portal ? 'E-mail' : 'Usuário ou e-mail',
        {type:portal ? 'email' : 'text',value:prefill,extra:'autocomplete="username" autocapitalize="none"'})}
    ${input('password','Senha',{type:'password',extra:activation ? 'minlength="12" autocomplete="new-password"' : 'autocomplete="current-password"'})}
    <p class="form-error" role="alert"></p><button class="gold" type="submit">${activation ? 'Ativar acesso' : 'Entrar'}</button></form>
    <a class="nav-link" href="${route(portal ? '/' : '/portal/')}">${portal ? 'Acesso da equipe' : 'Área do cliente'}</a></div></section></main>`;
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
    if (!response.ok) throw new Error('Confira o e-mail e a senha.');
    location.reload();
  });
}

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
  state.work = await api('/api/work');
  if (state.view === 'case') state.currentCase = await api('/api/cases/' + state.currentCase.case.id);
  renderWork();
}

const navs = [
  ['home','Visão geral','◫','ADMIN JURIDICO FINANCEIRO'],
  ['cases','Processos','▤','ADMIN JURIDICO'],
  ['agenda','Prazos e agenda','◷','ADMIN JURIDICO'],
  ['clients','Clientes','♙','ADMIN JURIDICO FINANCEIRO'],
  ['finance','Financeiro','◇','ADMIN FINANCEIRO'],
  ['contracts','Contratos','▱','ADMIN FINANCEIRO'],
  ['leads','Interessados','◎','ADMIN JURIDICO'],
  ['support','Atendimentos do portal','◌','ADMIN JURIDICO'],
  ['team','Equipe e acessos','⚿','ADMIN']
];

function renderWork() {
  const view = state.view;
  const active = view === 'case' ? 'cases' : view;
  const initials = state.session.name.split(/\s+/).slice(0,2).map(p => p[0]).join('').toUpperCase();
  app.innerHTML = `<div class="layout"><aside class="sidebar">${logo}
    <nav aria-label="Módulos">${navs.filter(n => n[3].split(' ').includes(state.session.role)).map(([key,label,glyph]) =>
      `<button data-action="nav" data-id="${key}" ${active === key ? 'aria-current="page"' : ''}>
      <span aria-hidden="true" class="side-icon">${glyph}</span>${label}</button>`).join('')}</nav>
    <div class="sidebar-footer">${role('ADMIN') ? `<a class="button" href="${route('/editorial')}">Painel editorial ↗</a>` : ''}
    ${button('Instalar ERP','install','','')}${button('Sair','logout','','')}</div></aside>
    <main class="main"><div class="topbar"><div class="actions"><span>Danilo Carreira Advogados</span>
      ${button('Buscar no ERP','search')}</div><div class="account">
      <span class="avatar" aria-hidden="true">${e(initials)}</span><div><strong>${e(state.session.name)}</strong>
      <div class="meta">${roles[state.session.role]}</div></div></div></div>
      <div class="content">${views[view]()}</div></main></div>`;
}

const pending = tasks => tasks.filter(task => !task.completed_at);
function taskTable(tasks) {
  return table(['Compromisso','Processo','Data','Situação',''], tasks.map(t => [
    detail(t.title, t.kind), e(t.case_title || state.currentCase?.case.title),
    date(t.due_on), t.completed_at ? tag('Concluído','good') : t.due_on < today() ? tag('Vencido','bad') : tag('Pendente'),
    t.completed_at ? '' : button('Concluir','complete',t.id)
  ]), 'Nenhum compromisso cadastrado.');
}

const views = {
  home() {
    const {cases,tasks,invoices,clients,expenses} = state.work;
    const finance = role('ADMIN','FINANCEIRO');
    const legal = role('ADMIN','JURIDICO');
    const upcoming = pending(tasks);
    const outstanding = invoices.reduce((sum,i) => sum + Number(i.amount) - Number(i.paid), 0);
    const received = invoices.reduce((sum,i) => sum + Number(i.paid), 0);
    return `<section class="hero"><div><h1>Visão geral</h1><p>${legal ? 'Acompanhe os prazos e os processos do escritório.' :
      'Acompanhe honorários, recebimentos e despesas do escritório.'}</p></div>
      ${legal ? button('Novo processo','case-new','','gold') : button('Novo contrato','contract','','gold')}</section>
      <div class="metric-strip">${legal ? metric('Processos em andamento',cases.filter(c => c.status === 'Em andamento').length) +
      metric('Compromissos em aberto',upcoming.length) : metric('Clientes cadastrados',clients.length)}
      ${finance ? metric('Honorários a receber',currency(outstanding)) + metric('Total recebido',currency(received)) : ''}</div>
      ${legal ? panel('Próximos compromissos',taskTable(upcoming.slice(0,6)),button('Ver agenda','nav','agenda')) :
        panel('Despesas a pagar',expenseTable(expenses.filter(row => !row.paid_on).slice(0,6)),button('Abrir financeiro','nav','finance'))}`;
  },
  cases() {
    return titled('Processos','Carteira de casos judiciais e extrajudiciais.',button('Novo processo','case-new','','')) +
      panel('Carteira de processos',table(['Processo','Cliente','Responsável','Situação','Portal'],state.work.cases.map(c => [
        button(c.title,'open-case',c.id,'table-link') + `<div class="meta">${e(c.cnj || c.area)}</div>`,e(c.client),e(c.owner),
        tag(c.status,c.status === 'Encerrado' ? 'good' : ''),tag(c.shared ? 'Disponível' : 'Privado',c.shared ? 'good' : '')
      ]), 'Cadastre o primeiro processo para acompanhar o caso.'));
  },
  agenda() {
    return titled('Prazos e agenda','Acompanhe prazos, audiências e tarefas confirmados pela equipe.',
      button('Novo compromisso','task','','')) + panel('Compromissos',taskTable(state.work.tasks));
  },
  clients() {
    return titled('Clientes','Cadastros e acessos individuais ao portal.',
      role('ADMIN','FINANCEIRO') ? button('Novo cliente','client','','') : '') +
      panel('Carteira de clientes',table(['Cliente','Telefone','Portal',''],state.work.clients.map(c => [
        button(c.name,'client-profile',c.id,'table-link') + `<div class="meta">${e(c.email)}</div>`,e(c.phone || '—'),tag(c.portal_active ? 'Ativo' : 'Sem acesso',c.portal_active ? 'good' : ''),
        role('ADMIN') ? `<div class="actions">${c.portal_active ? button('Revogar','revoke',c.id) :
          button('Gerar convite','invite',c.id)}</div>` : ''
      ])));
  },
  finance() {
    const {invoices, expenses} = state.work;
    const total = invoices.reduce((sum,i) => sum + Number(i.amount),0);
    const paid = invoices.reduce((sum,i) => sum + Number(i.paid),0);
    const spent = expenses.filter(x => x.paid_on).reduce((sum,x) => sum + Number(x.amount),0);
    return titled('Financeiro','Honorários, parcelas, recebimentos e despesas.',
       button('Nova despesa','expense') + button('Novo contrato','contract','','')) +
      `<div class="metric-strip">${metric('A receber',currency(total-paid))}${metric('Recebido',currency(paid))}
       ${metric('Despesas pagas',currency(spent))}${metric('Entradas menos saídas',currency(paid-spent))}</div>` +
      panel('Parcelas de honorários',table(['Honorários','Vencimento','Valor','Saldo','Situação',''],invoices.map(i => [
        detail(i.description,`${i.client} · Parcela ${i.installment}`),date(i.due_on),currency(i.amount),
        currency(Number(i.amount)-Number(i.paid)),dueStatus(i),button('Abrir parcela','invoice',i.id)
      ]))) + panel('Despesas e repasses',expenseTable(expenses));
  },
  contracts() {
    return titled('Contratos','Formalização externa e aprovação antes da geração de parcelas.',
      button('Novo contrato','contract','','')) +
      panel('Contratos de honorários',table(['Contrato','Cliente','Valor','Situação',''],state.work.contracts.map(c => [
        detail(c.description,'Contrato #' + c.id),e(c.client),currency(c.total),tag(c.status,c.status === 'Ativo' ? 'good' : ''),
        button('Abrir contrato','contract-detail',c.id)
      ]),'Nenhum contrato cadastrado.'));
  },
  leads() {
    return titled('Interessados','Acompanhe os contatos do site e as conversões.',
      button('Nova oportunidade','lead-new','','')) +
      panel('Oportunidades',table(['Nome','Origem','Responsável','Retorno','Situação'],state.work.leads.map(l => [
        button(l.name,'open-lead',l.id,'table-link') + `<div class="meta">${e(l.email)}</div>`,
        detail(l.source,l.requested_service),e(l.owner || 'Sem responsável'),date(l.next_contact_on || l.intake_due),
        tag(l.status,l.converted_at ? 'good' : '')
      ]), 'Nenhuma oportunidade disponível.'));
  },
  support() {
    return titled('Atendimentos do portal','Solicitações enviadas por clientes autenticados.') +
      panel('Solicitações',table(['Assunto','Cliente','Entrada','Prazo de triagem','Situação',''],state.work.support.map(r => [
        e(r.subject),e(r.client),date(r.created_at),date(r.intake_due),tag(r.status),
        button('Abrir solicitação','support',r.id),
      ]),'Nenhuma solicitação disponível.'));
  },
  team() {
    return titled('Equipe e acessos','Perfis internos e histórico de alterações.',
      button('Novo usuário','team','','')) +
      panel('Usuários',table(['Pessoa','Perfil','Acesso',''],state.work.team.map(a => [
        detail(a.name,a.email),e(roles[a.role]),tag(a.enabled ? 'Ativo' : 'Suspenso',a.enabled ? 'good' : ''),
        button(a.enabled ? 'Suspender' : 'Reativar','team-toggle',a.id)
      ]))) + panel('Atividade recente',table(['Data','Responsável','Ação','Registro'],state.work.audit.map(a => [
        date(a.created_at),e(a.actor || 'Portal / integração'),e(a.action),e(a.entity + ' #' + a.entity_id)
      ])));
  },
  case() {
    const data = state.currentCase;
    const c = data.case;
    return titled(c.title,(c.cnj ? c.cnj + ' · ' : '') + c.area,
      button('Voltar à carteira','nav','cases') + button('Editar processo','case-edit',c.id,'')) +
      panel('Ficha do processo',`<div class="details"><div class="actions">${tag(c.status)}
        ${tag(c.shared ? 'Visível no portal' : 'Privado',c.shared ? 'good' : '')}</div>
        <p class="preline">${e(c.notes || 'Sem anotações internas.')}</p></div>`) +
      panel('Andamentos',data.updates.length ? `<ul class="timeline">${data.updates.map(u => `<li>
        <div class="actions"><span class="meta">${date(u.created_at)}</span>${tag(u.shared ? 'Compartilhado' : 'Privado')}</div>
        <p class="preline">${e(u.description)}</p></li>`).join('')}</ul>` : empty('Nenhum andamento registrado.'),
        button('Registrar andamento','update',c.id)) +
      panel('Compromissos',taskTable(data.tasks),button('Novo compromisso','task',c.id)) +
      panel('Documentos',table(['Arquivo','Versão','Visibilidade',''],data.documents.map(d => [
        e(d.name),e(d.version),tag(d.shared ? 'Compartilhado' : 'Privado',d.shared ? 'good' : ''),
        `<div class="actions">${download(d.id)}${button('Nova versão','version',d.id)}
        ${button(d.shared ? 'Revogar acesso' : 'Compartilhar','sharing',d.id)}</div>`
      ])),button('Anexar documento','upload',c.id));
  }
};

function expenseTable(expenses) {
  return table(['Despesa','Vencimento','Valor','Situação',''],expenses.map(x => [
    detail(x.description,x.category),date(x.due_on),currency(x.amount),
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
  const open = data.invoices.reduce((sum,i) => sum + Number(i.amount) - Number(i.paid),0);
  const paid = data.receipts.reduce((sum,r) => sum + Number(r.amount),0);
  app.innerHTML = `<main class="portal"><header>${logo}<div class="actions">
    ${button('Instalar portal','install','','gold')}${button('Sair','logout')}</div></header>
    <div class="content">${titled('Área do cliente','Olá, ' + state.session.name + '.')}
    <div class="metric-strip">${metric('Processos compartilhados',data.cases.length)}${metric('Saldo a pagar',currency(open))}
    ${metric('Pagamentos registrados',currency(paid))}</div>
    ${panel('Meus processos',data.cases.length ? data.cases.map(c => {
      const updates = data.updates.filter(u => u.case_id === c.id);
      const docs = data.documents.filter(d => d.case_id === c.id);
      return `<details class="portal-case"><summary>${e(c.title)}</summary><div class="details">
        <div class="actions">${tag(c.status)}<span class="meta">${e(c.cnj || c.area)}</span></div>
        <h3>Andamentos compartilhados</h3>
        ${updates.length ? updates.map(u => `<div><span class="meta">${date(u.created_at)}</span>
          <p class="preline">${e(u.description)}</p></div>`).join('') : '<p class="muted">Nenhum andamento disponível.</p>'}
        ${docs.length ? '<h3>Documentos</h3>' + docs.map(d => `<div class="actions">${download(d.id)} ${e(d.name)}</div>`).join('') : ''}
        </div></details>`;
    }).join('') : empty('O escritório ainda não compartilhou processos com você.'))}
    ${panel('Minhas parcelas',data.invoices.length ? data.invoices.map(i => `<div class="portal-bill">
      <div>${detail(i.description,`Parcela ${i.installment} · Vencimento ${date(i.due_on)}`)}</div>
      <div class="actions"><strong>${currency(Number(i.amount)-Number(i.paid))}</strong>${dueStatus(i)}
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

function caseForm(editing) {
  const c = editing ? state.currentCase.case : {};
  const owners = state.work.team.filter(person => person.enabled && ['ADMIN','JURIDICO'].includes(person.role));
  const assignment = role('ADMIN') ? select('ownerId','Responsável',owners.map(a => [a.id,a.name])) : '';
  const fields = (editing ? '' : select('clientId','Cliente',clientOptions()) + assignment)
    + input('title','Título do processo',{value:c.title})
    + input('cnj','Número CNJ',{value:c.cnj,optional:true,extra:'placeholder="0000000-00.0000.0.00.0000"'})
    + select('area','Área de atuação',areas,c.area)
    + (editing ? select('status','Situação',['Em andamento','Suspenso','Encerrado'],c.status) : '')
    + textarea('notes','Anotações internas',c.notes) + checkbox('shared','Disponibilizar processo no portal',c.shared);
  formDialog(editing ? 'Editar processo' : 'Novo processo',fields,async (data, values) => {
    values.shared = data.has('shared');
    if (editing) {
      await post('/api/cases/' + c.id,values,'PUT');
      return;
    }
    values.clientId = Number(values.clientId);
    if (values.ownerId) values.ownerId = Number(values.ownerId);
    const created = await post('/api/cases',values);
    state.currentCase = {case:{id:created.id}};
    state.view = 'case';
  });
}

async function invoiceDialog(id) {
  const i = state.work.invoices.find(row => row.id === id);
  const balance = Number(i.amount) - Number(i.paid);
  const receipts = await api('/api/invoices/' + id + '/receipts');
  modal(i.description,`<div class="details"><p>${e(i.client)} · Parcela ${i.installment} · ${date(i.due_on)}</p>
    <div class="actions">${dueStatus(i)}<strong>Saldo ${currency(balance)}</strong></div>
    <div class="actions">${balance > 0 ? button('Registrar baixa','receipt',id,'') : ''}
    ${button('Configurar link de cobrança','payment-link',id)}</div></div>
    ${panel('Recebimentos',table(['Data','Forma','Valor','Situação'],receipts.map(r => [
      date(r.paid_on),e(r.method),currency(r.amount),
      r.reversed_at ? tag('Estornado') + `<div class="meta">${e(r.reversal_reason)}</div>`
        : button('Estornar','reverse',r.id)
    ]),'Nenhuma baixa registrada.'))}`);
}

function renderEditorial(articles) {
  state.articles = articles;
  app.innerHTML = `<main class="portal"><header>${logo}<div class="actions">
    ${role('ADMIN') ? `<a href="${route('/')}">Voltar ao ERP</a>` : ''}${button('Sair','logout')}</div></header>
    <div class="content">${titled('Painel editorial','Prepare, revise e publique os artigos do escritório.',
      button('Editar conteúdo institucional','site-content') + button('Novo artigo','article','',''))}
    ${panel('Artigos',table(['Título','Situação','Atualização',''],articles.map(a => [
      detail(a.title,a.slug),tag(a.published_at ? 'Publicado' : 'Rascunho',a.published_at ? 'good' : ''),
      date(a.updated_at),button('Editar','article',a.id)
    ]),'Crie o primeiro artigo do escritório.'))}</div></main>`;
}

function interactionHistory(interactions) {
  return panel('Histórico de atendimentos',interactions.length ? `<ul class="timeline">${interactions.map(i => `<li>
    <strong>${e(i.subject)}</strong><div class="meta">${date(i.happened_at)} · ${e(i.channel)} · ${e(i.owner)}</div>
    <p class="preline">${e(i.description)}</p>${i.next_steps ? `<p class="preline">${e(i.next_steps)}</p>` : ''}
    </li>`).join('')}</ul>` : empty('Nenhum atendimento registrado.'));
}

function interactionDialog(url) {
  formDialog('Registrar atendimento',
    select('channel','Canal',['Presencial','Telefone','WhatsApp','E-mail','Videoconferência','Consulta','Administrativo','Outro'])
      + input('happenedAt','Data e horário',{type:'datetime-local'})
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

const actions = {
  search: () => searchDialog(),
  'search-contract': id => actions['contract-detail'](id),
  nav: (_, key) => {
    state.view = key;
    renderWork();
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
  'case-new': () => caseForm(false),
  'case-edit': () => caseForm(true),
  client: () => formDialog('Novo cliente',
    input('name','Nome completo') + input('email','E-mail',{type:'email'}) + input('phone','Telefone',{type:'tel',optional:true}),
    (_, values) => post('/api/clients',values)),
  invite: async id => {
    const invite = await post('/api/clients/' + id + '/invite',{});
    modal('Convite para o portal',`<div class="form-grid"><p>Compartilhe este link com o cliente. O convite pode ser usado uma vez e expira em 48 horas.</p>
      <label>Link do convite<input id="invite-link" readonly value="${e(invite.url)}"></label>
      <div class="actions">${button('Copiar convite','copy','','')}</div></div>`);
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
  task: id => formDialog('Novo compromisso',
    select('caseId','Processo',caseOptions(),id || '') + input('title','Descrição')
      + select('kind','Tipo',['Prazo','Audiência','Tarefa']) + dateInput('dueOn','Data'),
    (_, data) => post('/api/tasks',{...data,caseId:Number(data.caseId)})),
  complete: async id => {
    await post('/api/tasks/' + id + '/complete',{},'PUT');
    await refresh();
    notify('Compromisso concluído.');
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
        linkedCase.replaceChildren(new Option('Sem vínculo',''),...state.work.cases
          .filter(item => item.client_id === Number(client.value)).map(item => new Option(item.title,item.id)));
      };
      client.addEventListener('change',updateOptions);
      updateOptions();
    }
  },
  'contract-detail': id => {
    const choice = state.work.contracts.find(c => c.id === id);
    const action = choice.status === 'Rascunho' ? button('Marcar para assinatura','contract-send',id,'') :
      choice.status === 'Aguardando assinatura' ? button('Registrar assinatura externa','contract-sign',id,'') :
      choice.status === 'Assinado' && role('ADMIN') ? button('Aprovar e gerar parcelas','contract-activate',id,'') :
      choice.status === 'Ativo' && role('ADMIN') ? button(choice.portal_visible ? 'Retirar do portal' : 'Liberar no portal','contract-publish',id) : '';
    modal(choice.description,`<div class="details"><p>${e(choice.client)} · ${currency(choice.total)}</p>
      <div class="actions">${tag(choice.status)}${action}</div>
      ${choice.signed_on ? `<p>Assinatura externa registrada em ${date(choice.signed_on)}.</p><p>${e(choice.signature_reference)}</p>` : ''}
      </div>`);
  },
  'contract-send': id => formDialog('Marcar contrato para assinatura','<p>Registre aqui a etapa. A assinatura é realizada fora do ERP.</p>',
    () => post('/api/contracts/' + id + '/send',{},'PUT'),'Confirmar etapa'),
  'contract-sign': id => formDialog('Registrar assinatura externa',
    dateInput('signedOn','Data da assinatura') + input('reference','Referência do documento assinado'),
    (_, values) => post('/api/contracts/' + id + '/signature',values,'PUT')),
  'contract-activate': id => formDialog('Ativar contrato','<p>A aprovação cria as parcelas no financeiro na mesma operação.</p>',
    () => post('/api/contracts/' + id + '/activate',{},'PUT'),'Aprovar e gerar parcelas'),
  'contract-publish': id => {
    const c = state.work.contracts.find(item => item.id === id);
    formDialog(c.portal_visible ? 'Retirar do portal' : 'Liberar no portal',
      '<p>O cliente terá acesso ao resumo deste contrato conforme a liberação.</p>',
      () => post('/api/contracts/' + id + '/publication',{visible:!c.portal_visible},'PUT'),'Confirmar');
  },
  invoice: invoiceDialog,
  receipt: id => {
    const invoice = state.work.invoices.find(i => i.id === id);
    formDialog('Registrar recebimento',
      `<p>Saldo da parcela ${currency(Number(invoice.amount)-Number(invoice.paid))}</p>` + amountField('amount','Valor recebido')
      + select('method','Forma de pagamento',['Pix','Boleto','Transferência','Dinheiro','Cartão']) + dateInput('paidOn','Data do recebimento',today()),
      (_, values) => post('/api/invoices/' + id + '/receipts',values),'Registrar baixa');
  },
  reverse: id => formDialog('Estornar recebimento',input('reason','Justificativa'),
    (_, values) => post('/api/receipts/' + id + '/reverse',values,'PUT'),'Estornar'),
  'payment-link': id => formDialog('Link de cobrança',
    '<p class="muted">Use o link HTTPS emitido pelo banco ou provedor. O portal mostra esse link enquanto a parcela não tiver baixa.</p>'
      + input('url','Link',{type:'url',optional:true,value:state.work.invoices.find(i => i.id === id).payment_url}),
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
  'team-toggle': id => {
    const person = state.work.team.find(a => a.id === id);
    formDialog(person.enabled ? 'Suspender acesso' : 'Reativar acesso',`<p>${e(person.name)}</p>`,
      () => post('/api/team/' + id + '/enabled',{enabled:!person.enabled},'PUT'));
  },
  'lead-new': () => formDialog('Nova oportunidade',input('name','Nome')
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
      : '<p>O cadastro vai reaproveitar os dados e os atendimentos da oportunidade.</p>';
    formDialog('Converter em cliente',fields,
      (_, values) => post('/api/leads/' + id + '/convert',{existingClientId:values.existingClientId ? Number(values.existingClientId) : null}),
      'Confirmar conversão');
  },
  'interaction-lead': id => interactionDialog('/api/leads/' + id + '/interactions'),
  'interaction-client': id => interactionDialog('/api/clients/' + id + '/interactions'),
  'client-profile': async id => {
    const data = await api('/api/clients/' + id);
    const c = data.client;
    modal(c.name,`<div class="details"><p>${e(c.email)} · ${e(c.phone || 'Sem telefone informado')}</p>
      ${c.source ? `<p class="meta">Origem ${e(c.source)}</p>` : ''}
      ${role('ADMIN','JURIDICO') ? `<div class="actions">${button('Registrar atendimento','interaction-client',id)}</div>` : ''}
      </div>
      ${role('ADMIN','JURIDICO') ? panel('Processos',table(['Processo','Área','Situação'],data.cases.map(item => [
        e(item.title),e(item.area),tag(item.status)]))) + interactionHistory(data.interactions) : ''}
      ${role('ADMIN','FINANCEIRO') ? panel('Honorários',table(['Parcela','Vencimento','Valor','Situação'],data.invoices.map(i => [
        detail(i.description,i.installment),date(i.due_on),currency(i.amount),dueStatus(i)]))) : ''}`);
  },
  'portal-request': () => formDialog('Solicitar atendimento',input('subject','Assunto') + textarea('message','Mensagem','',true),
    (_, values) => post('/api/portal/requests',values),'Enviar solicitação'),
  support: id => {
    const request = state.work.support.find(item => item.id === id);
    formDialog('Atender solicitação',`<p><strong>${e(request.client)} · ${e(request.subject)}</strong></p>
      <p class="preline">${e(request.message)}</p>`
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
      + input('slug','Endereço do artigo',{value:article.slug,extra:'pattern="[a-z0-9]+(-[a-z0-9]+)*"'})
      + textarea('summary','Resumo',article.summary,true) + textarea('body','Conteúdo',article.body,true)
      + checkbox('published','Publicar no feed do site',Boolean(article.published_at)),
      (data, values) => post('/api/editorial/articles' + (id ? '/' + id : ''),
        {...values,published:data.has('published')},id ? 'PUT' : 'POST'));
  },
  install: async () => {
    if (installPrompt) {
      await installPrompt.prompt();
      installPrompt = null;
      return;
    }
    modal('Instalar o portal',`<p>No Safari do iPhone, toque em Compartilhar e depois em Adicionar à Tela de Início.</p>
      <p>No Chrome ou Edge, abra o menu do navegador e procure por Instalar ou Adicionar à tela inicial.</p>`);
  },
  logout: async () => {
    await api('/logout',{method:'POST'});
    location.reload();
  }
};

document.addEventListener('click', async event => {
  const target = event.target.closest('[data-action]');
  const action = target && actions[target.dataset.action];
  if (!action || target.disabled) return;
  const key = target.dataset.id;
  target.disabled = true;
  try {
    await action(Number(key),key);
  } catch (error) {
    notify(error.message);
  } finally {
    target.disabled = false;
  }
});

init();
