import { spawn } from "node:child_process";
import { createCipheriv, createDecipheriv, randomBytes } from "node:crypto";
import { createReadStream, createWriteStream } from "node:fs";
import { mkdir, mkdtemp, open, readFile, rename, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { pipeline } from "node:stream/promises";

const header = Buffer.from("RPBK01");
const ivSize = 12;
const authSize = 16;
const [command,target] = process.argv.slice(2);
const keyFile = process.env.ERP_BACKUP_KEY_FILE;
if (!["backup","conferir"].includes(command) || !target || !keyFile) {
  throw new Error("Defina ERP_BACKUP_KEY_FILE e use backup <diretório> ou conferir <arquivo>.");
}
const text = (await readFile(keyFile,"utf8")).trim();
if (!/^[a-f0-9]{64}$/i.test(text)) throw new Error("A chave deve ter 32 bytes em hexadecimal.");
const key = Buffer.from(text,"hex");
const compose = process.env.ERP_COMPOSE_PROJECT || "carreira-juridico";

function postgres(args, { input = false, output = false } = {}) {
  const child = spawn("docker",["compose","-p",compose,"exec","-T","db",...args],{
    stdio:[input ? "pipe" : "ignore",output ? "pipe" : "ignore","inherit"],
  });
  const finished = new Promise((done,reject) => {
    child.once("error",reject);
    child.once("exit",code => code === 0 ? done() : reject(new Error("Comando PostgreSQL falhou com código " + code)));
  });
  return {child,finished};
}

async function backup() {
  const folder = resolve(target);
  await mkdir(folder,{recursive:true,mode:0o700});
  const timestamp = new Date().toISOString().replace(/:/g,"-");
  const final = join(folder,"erp-juridico-" + timestamp + ".dump.gcm");
  const pending = final + ".parcial-" + randomBytes(8).toString("hex");
  const iv = randomBytes(ivSize);
  const cipher = createCipheriv("aes-256-gcm",key,iv);
  cipher.setAAD(header);
  try {
    const file = await open(pending,"wx",0o600);
    try {
      await file.write(Buffer.concat([header,iv]));
    } finally {
      await file.close();
    }
    const {child,finished} = postgres(["pg_dump","-U","carreira","-d","carreira","--format=custom"],{output:true});
    await Promise.all([finished,
      pipeline(child.stdout,cipher,createWriteStream(pending,{flags:"a"})),
    ]);
    const complete = await open(pending,"a");
    try {
      await complete.write(cipher.getAuthTag());
      await complete.sync();
    } finally {
      await complete.close();
    }
    await rename(pending,final);
    console.log(final);
  } finally {
    await rm(pending,{force:true});
  }
}

async function check() {
  const source = resolve(target);
  const input = await open(source,"r");
  const tmp = await mkdtemp(join(tmpdir(),"rp-restore-"));
  try {
    const size = (await input.stat()).size;
    const prefix = Buffer.alloc(header.length+ivSize);
    const tag = Buffer.alloc(authSize);
    if (size <= prefix.length+tag.length) throw new Error("Arquivo incompleto.");
    await input.read(prefix,0,prefix.length,0);
    if (!prefix.subarray(0,header.length).equals(header)) throw new Error("Formato de backup inválido.");
    await input.read(tag,0,tag.length,size-tag.length);
    const decipher = createDecipheriv("aes-256-gcm",key,prefix.subarray(header.length));
    decipher.setAAD(header);
    decipher.setAuthTag(tag);
    const local = join(tmp,"archive.dump");
    await pipeline(createReadStream(source,{start:prefix.length,end:size-tag.length-1}),decipher,
      createWriteStream(local,{flags:"wx",mode:0o600}));

    const database = "conferencia_" + randomBytes(10).toString("hex");
    await postgres(["createdb","-U","carreira",database]).finished;
    try {
      const restore = postgres(["pg_restore","-U","carreira","-d",database,"--exit-on-error","--no-owner"],{input:true});
      await Promise.all([restore.finished,pipeline(createReadStream(local),restore.child.stdin)]);
      await postgres(["psql","-v","ON_ERROR_STOP=1","-U","carreira","-d",database,"-c",
        "select count(*) from clients; select count(*) from document_versions; select count(*) from flyway_schema_history;"]).finished;
      console.log("Autenticação do arquivo e restauração em banco temporário verificadas.");
    } finally {
      await postgres(["dropdb","-U","carreira",database]).finished;
    }
  } finally {
    await input.close();
    await rm(tmp,{recursive:true,force:true});
  }
}

if (command === "backup") await backup(); else await check();
