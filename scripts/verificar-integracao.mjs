import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { setTimeout as wait } from "node:timers/promises";

if (!process.argv.includes("--dados-de-teste")) {
  throw new Error("Use --dados-de-teste em uma instalação local. O teste grava registros fictícios.");
}
const homologation = process.argv.includes("--homologacao-rpcaconde");
const checkUrl = (name, fallback, hostedPath) => {
  const hosted = "https://www.rpcaconde.com.br/" + hostedPath + "/";
  const url = new URL(process.env[name] ?? (homologation ? hosted : fallback));
  if (homologation) {
    assert.equal(url.href, hosted, "A verificação remota só aceita o endereço de homologação.");
  } else {
    assert.ok(["localhost", "127.0.0.1", "[::1]"].includes(url.hostname), "O teste só aceita instalações locais.");
  }
  return new URL(url.href.replace(/\/+$/, "") + "/");
};
const erp = checkUrl("ERP_CHECK_URL", "http://127.0.0.1:4201", "rp-juridico");
const site = checkUrl("SITE_CHECK_URL", "http://127.0.0.1:4203", "danilo-carreira");
const config = Object.fromEntries(readFileSync(homologation ? ".env.homologacao-acessos" : ".env", "utf8").split("\n")
  .filter(line => /^(ADMIN_(EMAIL|PASSWORD|LOGIN_ALIAS)|GATE_(USER|PASSWORD))=/.test(line))
  .map(line => [line.slice(0,line.indexOf("=")),line.slice(line.indexOf("=")+1)]));
const authorization = homologation
  ? "Basic " + Buffer.from(config.GATE_USER + ":" + config.GATE_PASSWORD).toString("base64") : null;
const endpoint = (path,base) => new URL(path.replace(/^\//,""),base);
const siteFetch = (path, options = {}) => {
  const headers = new Headers(options.headers);
  if (authorization) headers.set("Authorization",authorization);
  return fetch(endpoint(path,site),{...options,headers,signal:AbortSignal.timeout(12000)});
};
const suffix = randomUUID().slice(0,8);
const email = "integracao-" + suffix + "@example.test";
const customerPassword = randomUUID();

function json(data) {
  return { headers:{"Content-Type":"application/json"},body:JSON.stringify(data) };
}

function session() {
  const stash = new Map();
  const call = async (path, options = {}) => {
    const headers = new Headers(options.headers);
    headers.set("Cookie",[...stash].map(pair => pair.join("=")).join("; "));
    const response = await fetch(endpoint(path,erp), {...options,headers,redirect:"manual",signal:AbortSignal.timeout(6000)});
    for (const item of response.headers.getSetCookie()) {
      const cookie = item.split(";")[0];
      const split = cookie.indexOf("=");
      const name = cookie.slice(0,split);
      const value = cookie.slice(split+1);
      if (value) stash.set(name,value); else stash.delete(name);
    }
    return response;
  };
  const get = async path => {
    const response = await call(path);
    assert.equal(response.status,200,path);
    return response.json();
  };
  const mutate = async (method,path,data,expected = 200) => {
    const {csrf} = await get("/api/session");
    const options = json(data);
    options.headers["X-XSRF-TOKEN"] = csrf;
    const response = await call(path,{method,...options});
    const body = await response.text();
    assert.equal(response.status,expected,path + " " + body);
    return body ? JSON.parse(body) : null;
  };
  const login = async (username,password) => {
    const {csrf} = await get("/api/session");
    const response = await call("/login",{method:"POST",headers:{"X-XSRF-TOKEN":csrf},
      body:new URLSearchParams({username,password})});
    assert.equal(response.status,204,"Credencial local inválida.");
  };
  return { call,get,mutate,login };
}

const admin = session();
await admin.login(config.ADMIN_LOGIN_ALIAS || config.ADMIN_EMAIL, config.ADMIN_PASSWORD);
const portalLink = await siteFetch("/portal", {redirect:"manual"});
assert.equal(portalLink.status,307);
assert.equal(portalLink.headers.get("location"),endpoint("portal/",erp).href);

const payload = { name:"Contato fictício " + suffix,email,phone:"(14) 90000-1212",caseType:"civil",
  message:"Verificação automatizada com dados fictícios.",requestedService:"Agendamento",lgpd:true };
const submission = json(payload);
submission.headers["Idempotency-Key"] = randomUUID();
for (let attempt = 0; attempt < 2; attempt++) {
  const response = await siteFetch("/api/contact",{method:"POST",...submission});
  assert.equal(response.status,202,await response.text());
}
let lead;
for (let attempt = 0; attempt < 10; attempt++) {
  const matches = (await admin.get("/api/work?view=leads")).leads.filter(row => row.email === email);
  assert.equal(matches.length,1);
  [lead] = matches;
  if (lead.intake_due) break;
  await wait(600);
}
assert.ok(lead.intake_due,"O worker não gerou o prazo de triagem.");
assert.equal(lead.requested_service,"Agendamento");
const id = lead.id;
await admin.mutate("POST","/api/leads/"+id+"/interactions",{
  channel:"Telefone",happenedAt:new Date().toISOString(),durationMinutes:15,subject:"Triagem inicial",
  description:"Atendimento fictício registrado.",nextSteps:"Separar documentos."
});
const customer = await admin.mutate("POST","/api/leads/"+id+"/convert",{});
assert.deepEqual(await admin.mutate("POST","/api/leads/"+id+"/convert",{}),customer);
assert.equal((await admin.get("/api/clients/"+customer.id)).interactions.length,1);
const contract = await admin.mutate("POST","/api/contracts",{
  clientId:customer.id,description:"Honorários fictícios " + suffix,total:100,installments:3,firstDue:"2030-01-31"
});
await admin.mutate("PUT","/api/contracts/"+contract.id+"/activate",{},400);
await admin.mutate("PUT","/api/contracts/"+contract.id+"/send",{});
await admin.mutate("PUT","/api/contracts/"+contract.id+"/signature",{signedOn:"2026-01-01",reference:"Assinatura externa fictícia"});
await admin.mutate("PUT","/api/contracts/"+contract.id+"/activate",{});
await admin.mutate("PUT","/api/contracts/"+contract.id+"/activate",{});
const bills = (await admin.get("/api/work?view=finance&q="+encodeURIComponent(suffix))).invoices.filter(row => row.contract_id === contract.id);
assert.deepEqual(bills.map(row => row.amount),[33.33,33.33,33.34]);
assert.deepEqual(bills.map(row => row.due_on),["2030-01-31","2030-02-28","2030-03-31"]);

const invite = await admin.mutate("POST","/api/clients/"+customer.id+"/invite",{});
const token = new URLSearchParams(new URL(invite.url).hash.slice(1)).get("convite");
const client = session();
await client.mutate("POST","/api/activate",{token,password:customerPassword});
await client.login(email,customerPassword);
assert.equal((await client.get("/api/portal")).invoices.length,0);
await admin.mutate("PUT","/api/contracts/"+contract.id+"/publication",{visible:true});
assert.equal((await client.get("/api/portal")).invoices.length,3);
assert.equal((await client.call("/api/search?q=Ca")).status,403);
await client.mutate("POST","/api/portal/requests",{subject:"Retorno " + suffix,message:"Solicitação fictícia."});
let request;
for (let attempt = 0; attempt < 10; attempt++) {
  request = (await admin.get("/api/work?view=support")).support.find(row => row.client_id === customer.id);
  if (request?.intake_due) break;
  await wait(600);
}
assert.ok(request?.intake_due);
await admin.mutate("PUT","/api/support/"+request.id,{status:"Em atendimento",reply:"Rascunho interno"});
assert.equal((await client.get("/api/portal")).requests[0].reply,"");
await admin.mutate("PUT","/api/support/"+request.id,{status:"Respondida",reply:"Retorno registrado."});
assert.equal((await client.get("/api/portal")).requests[0].reply,"Retorno registrado.");
assert.ok((await admin.get("/api/search?q="+suffix)).items.length >= 2);
console.log("Verificados: site → CRM → tarefa assíncrona → atendimento → cliente → contrato → parcelas → portal e retorno do escritório.");

const ownCase = await admin.mutate("POST","/api/cases",{
  clientId:customer.id,title:"Processo fictício "+suffix,area:"Civil",notes:"Observação estritamente interna.",shared:true,
});
const foreignClient = await admin.mutate("POST","/api/clients",{
  name:"Cliente isolado "+suffix,email:"isolamento-"+suffix+"@example.test",phone:"",
});
const otherCase = await admin.mutate("POST","/api/cases",{
  clientId:foreignClient.id,title:"Processo privado "+suffix,area:"Civil",shared:true,
});
await admin.mutate("POST","/api/cases/"+ownCase.id+"/updates",{description:"Andamento público de teste",shared:true});
await admin.mutate("POST","/api/cases/"+ownCase.id+"/updates",{description:"Andamento estritamente interno",shared:false});
await admin.mutate("POST","/api/tasks",{caseId:ownCase.id,title:"Prazo de verificação",dueOn:"2030-01-31",kind:"Prazo"});
const task = (await admin.get("/api/cases/"+ownCase.id)).tasks.find(item => item.case_id === ownCase.id);
await admin.mutate("PUT","/api/tasks/"+task.id+"/complete",{});
assert.ok((await admin.get("/api/cases/"+ownCase.id)).tasks[0].completed_at);
const upload = async (caseId, text) => {
  const {csrf} = await admin.get("/api/session");
  const body = new FormData();
  body.set("file", new Blob([text],{type:"text/plain"}), "verificacao.txt");
  body.set("shared","true");
  const response = await admin.call("/api/cases/"+caseId+"/documents", {method:"POST",body,headers:{"X-XSRF-TOKEN":csrf}});
  assert.equal(response.status,200,await response.text());
  return (await admin.get("/api/cases/"+caseId)).documents[0].id;
};
const ownFile = await upload(ownCase.id,"Arquivo fictício autorizado");
const otherFile = await upload(otherCase.id,"Arquivo fictício restrito");
const shown = await client.get("/api/portal");
assert.equal(shown.cases.length,1);
assert.equal(shown.updates.length,1);
assert.equal(shown.updates[0].description,"Andamento público de teste");
assert.equal(await (await client.call("/api/documents/"+ownFile+"/download")).text(),"Arquivo fictício autorizado");
assert.equal((await client.call("/api/documents/"+otherFile+"/download")).status,404);
const {csrf} = await admin.get("/api/session");
const version = new FormData();
version.set("file",new Blob(["Segunda versão fictícia"]), "verificacao-v2.txt");
const versionResponse = await admin.call("/api/documents/"+ownFile+"/versions",{
  method:"POST",body:version,headers:{"X-XSRF-TOKEN":csrf},
});
assert.equal(versionResponse.status,200,await versionResponse.text());
assert.equal((await client.call("/api/documents/"+ownFile+"/download")).status,404);
await admin.mutate("PUT","/api/documents/"+ownFile+"/sharing",{shared:true});
assert.equal(await (await client.call("/api/documents/"+ownFile+"/download")).text(),"Segunda versão fictícia");
const invoice = bills[0];
await admin.mutate("POST","/api/invoices/"+invoice.id+"/receipts",{amount:10,method:"Pix",paidOn:"2026-12-09"});
assert.equal((await client.get("/api/portal")).invoices.find(row => row.id === invoice.id).paid,10);
const receipt = (await admin.get("/api/invoices/"+invoice.id+"/receipts"))[0];
await admin.mutate("PUT","/api/receipts/"+receipt.id+"/reverse",{reason:"Verificação de homologação"});
assert.equal((await client.get("/api/portal")).invoices.find(row => row.id === invoice.id).paid,0);
await admin.mutate("PUT","/api/clients/"+customer.id+"/revoke",{});
assert.equal((await client.call("/api/portal")).status,401);
console.log("Verificados: prazos manuais, documentos versionados, sigilo entre clientes, baixa parcial, estorno e revogação de sessão.");

const article = {
  title:"Artigo fictício " + suffix, slug:"verificacao-" + suffix,
  summary:"Conteúdo fictício para verificar a integração.",body:"Texto de verificação editorial.",published:false
};
assert.equal((await siteFetch("/artigos/"+article.slug)).status,404);
await admin.mutate("POST","/api/editorial/articles",article);
const articleId = (await admin.get("/api/editorial/articles")).find(item => item.slug === article.slug).id;
const currentSite = await admin.get("/api/public/site");
const original = {title:currentSite.title,introduction:currentSite.introduction,presentation:currentSite.presentation,
  contactEmail:currentSite.contact_email,openingHours:currentSite.opening_hours};
try {
  await admin.mutate("PUT","/api/editorial/articles/"+articleId,{...article,published:true});
  const publicArticle = await siteFetch("/artigos/"+article.slug);
  assert.equal(publicArticle.status,200);
  assert.ok((await publicArticle.text()).includes(article.title));
  const title = "Conteúdo institucional fictício " + suffix;
  await admin.mutate("PUT","/api/editorial/site",{...original,title});
  const home = await siteFetch("");
  assert.equal(home.status,200);
  assert.ok((await home.text()).includes(title));
} finally {
  await admin.mutate("PUT","/api/editorial/articles/"+articleId,article);
  await admin.mutate("PUT","/api/editorial/site",original);
}
assert.equal((await siteFetch("/artigos/"+article.slug)).status,404);
console.log("Verificados: artigo em rascunho fora do site, publicação, edição institucional e retirada do artigo.");
