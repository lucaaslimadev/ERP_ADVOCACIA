import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import test from 'node:test';

const app = readFileSync(new URL('../src/main/resources/static/app.js',import.meta.url),'utf8');
const source = app.slice(app.indexOf('async function djenFetch'),app.indexOf('async function syncNotices'));
const monitor = {sync_from:'2026-01-01',sync_until:'2026-01-02',oab_number:'123',oab_uf:'SP'};
const page = (count, ...ids) => ({count,items:ids.map(id=>({id}))});
function collect(pages, delivered, range=monitor) {
  const fetch = async () => ({ok:true,json:async()=>pages.shift()});
  const read = runInNewContext('('+source+')',{fetch,DJEN:'mock',URLSearchParams,wait:async()=>{}});
  return read(range,async (items,until)=>delivered.push([items.length,until]));
}
for (const [label,pages] of [
  ['página vazia antes do fim',[page(2,1),page(2)]],
  ['página repetida',[page(2,1),page(2,1)]],
  ['contagem ausente',[{items:[]}]],
  ['contagem mudou',[page(2,1),page(3,2)]],
  ['sem identificador',[page(1,null)]],
  ['mais de 3000 no mesmo dia',[page(3001),page(3001)]]
]) {
  test(label,async()=>{
    const delivered=[];
    await assert.rejects(collect(pages,delivered),/incompleta/);
    assert.deepEqual(delivered,[]);
  });
}
test('divide período cheio e confirma só intervalos completos',async()=>{
  const delivered=[];
  await collect([page(3001),page(2,1),page(2,2),page(0)],delivered);
  assert.deepEqual(delivered,[[2,'2026-01-01'],[0,'2026-01-02']]);
});
test('não descarta o começo de uma interrupção longa',async()=>{
  const delivered=[];
  await collect([page(0),page(0)],delivered,{...monitor,sync_until:'2026-02-02'});
  assert.deepEqual(delivered,[[0,'2026-01-31'],[0,'2026-02-02']]);
});
