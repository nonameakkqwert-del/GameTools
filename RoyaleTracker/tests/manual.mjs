import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const html = fs.readFileSync('app/src/main/assets/index.html', 'utf8');
const ids = new Map([...html.matchAll(/id="([^"]+)"/g)].map(([,id])=>[id,node()]));
function node() {
  return {value:'', hidden:false, checked:false, style:{}, dataset:{}, children:[],
    querySelectorAll:()=>[], getContext:()=>({}), classList:{toggle(){}},
    replaceChildren(){this.children=[]}, append(n){this.children.push(n)}};
}
ids.get('side').value='enemy';
const disk=new Map(), listeners=[], messages=[];
let now=0;
const context=vm.createContext({
  document:{getElementById:i=>ids.get(i),createElement:()=>node(),querySelectorAll:()=>[],body:node()},
  localStorage:{getItem:k=>disk.get(k),setItem:(k,v)=>disk.set(k,v)},
  window:{}, performance:{now:()=>now}, setInterval:fn=>listeners.push(fn), confirm:()=>true
});
const code=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const run=code=>vm.runInContext(code,context);
run(code);
assert.equal(ids.get('clock').textContent,'3:00');
assert.equal(ids.get('enemy').textContent,'5.0');
ids.get('start').onclick();now=2800;listeners[0]();
assert.equal(ids.get('enemy').textContent,'6.0');
ids.get('start').onclick();now=5600;listeners[0]();
assert.equal(ids.get('enemy').textContent,'6.0');
run("spend('Рыцарь',3,'enemy')");
assert.equal(ids.get('enemy').textContent,'3.0');
assert.equal(run("remaining('Рыцарь')"),4);
run("spend('Скелеты',1,'enemy')");
assert.equal(run("remaining('Рыцарь')"),3);
ids.get('undo').onclick();
assert.equal(ids.get('enemy').textContent,'3.0');
assert.equal(run("remaining('Рыцарь')"),4);
ids.get('save').onclick();
assert.equal(JSON.parse(disk.get('rt.history'))[0].events.length,1);
context.window.onModelHits([{name:' Mini_Pekka ',score:.9},{name:'mini pekka',score:.8}]);
assert.equal(ids.get('modelHits').children.length,1);
assert.match(ids.get('modelHits').children[0].textContent,/Мини П.Е.К.К.А · 90%/);
assert.equal(run("events.length"),1);
ids.get('side').value='own';
ids.get('modelHits').children[0].onclick();
assert.equal(run("events.at(-1).side"),'own');
assert.equal(run("events.at(-1).source"),'ONNX: подтверждено');
ids.get('reset').onclick();
assert.equal(run("events.length"),0);
ids.get('demo').onclick();
assert.equal(run("events.length"),5);
assert.equal(ids.get('known').textContent,'4/8');
console.log('Manual UI: clock, pause, spend, cycle, undo, save, model confirmation, reset, demo passed');
