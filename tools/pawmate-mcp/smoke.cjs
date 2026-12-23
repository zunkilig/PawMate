// Runs the real SDK server over stdio. Default uses an isolated local HTTP stub.
const http=require('http'),{spawn}=require('child_process'),assert=require('assert');
const path=require('path');let count=0,expired=false,empty=false;const live=process.argv.includes('--live');
const future=new Date(Date.now()+2*86400000).toISOString().slice(0,10);
const stub=http.createServer((req,res)=>{res.setHeader('Content-Type','application/json');if(expired){res.statusCode=401;res.end(JSON.stringify({success:false,errorMsg:'登录已过期'}));return;}
 const data=req.url.includes('/of/type')?[{id:'1',name:'本地演示医院',address:'演示地址',distance:120}]:req.url.includes('/doctors')&&!req.url.includes('/schedules')?[{id:'1',name:'林医生',specialty:'猫科',title:'兽医'}]:req.url.includes('/schedules')?[{id:'99',start_time:future+'T10:00:00',end_time:future+'T10:45:00',remaining:empty?0:2,closed_flag:0,booking_type:'NORMAL'}]:{id:'1',name:'本地演示医院'};
 res.end(JSON.stringify({success:true,data}));});
async function main(){let base='http://127.0.0.1:18081',token='isolated-test-token';if(!live){await new Promise(r=>stub.listen(0,'127.0.0.1',r));base='http://127.0.0.1:'+stub.address().port;}else{const code=await fetch(base+'/user/code?phone=13800000002',{method:'POST'}).then(r=>r.json());assert(code.success,code.errorMsg);const login=await fetch(base+'/user/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({phone:'13800000002',code:code.data.demoCode})}).then(r=>r.json());assert(login.success);token=login.data;}
 const child=spawn('java',['-jar',path.join(__dirname,'target/pawmate-mcp-1.0.0.jar')],{env:{...process.env,PAWMATE_BASE_URL:base,PAWMATE_TOKEN:token},windowsHide:true,stdio:['pipe','pipe','pipe']});
 child.on('exit',()=>{require('fs').writeFileSync(path.join(__dirname,'../../data/build-logs/mcp-process.log'),stderr);});
 let seq=0,buffer='',stderr='',pending=new Map();child.stderr.on('data',d=>{stderr+=d.toString();});child.stdout.on('data',chunk=>{buffer+=chunk.toString();let pos;while((pos=buffer.indexOf('\n'))>=0){const line=buffer.slice(0,pos);buffer=buffer.slice(pos+1);if(!line.trim())continue;let msg;try{msg=JSON.parse(line);}catch(e){throw Error('Non-protocol stdout');}if(msg.id&&pending.has(msg.id)){const p=pending.get(msg.id);clearTimeout(p.timer);pending.delete(msg.id);p.resolve(msg);}}});
 const rpc=(method,params)=>new Promise((resolve,reject)=>{const id=++seq;pending.set(id,{resolve,reject,timer:setTimeout(()=>reject(Error('MCP timeout '+method+' '+stderr.slice(-300))),12000)});child.stdin.write(JSON.stringify({jsonrpc:'2.0',id,method,params})+'\n');});
 const call=async(name,args)=>{const r=await rpc('tools/call',{name,arguments:args});assert(!r.error,JSON.stringify(r.error));return r.result;};
 try{
  const init=await rpc('initialize',{protocolVersion:'2025-03-26',capabilities:{},clientInfo:{name:'pawmate-smoke',version:'1.0'}});assert(init.result.serverInfo);count++;
  child.stdin.write(JSON.stringify({jsonrpc:'2.0',method:'notifications/initialized'})+'\n');
  const tools=await rpc('tools/list',{});assert.equal(tools.result.tools.length,3);count++;
  const hospitals=await call('find_nearby_hospitals',{x:120.14,y:30.27});assert(!hospitals.isError,JSON.stringify(hospitals));assert(JSON.parse(hospitals.content[0].text).hospitals.length);count++;
  const doctors=await call('list_hospital_doctors',{hospitalId:'1'});assert(!doctors.isError,JSON.stringify(doctors));count++;
  const slots=await call('list_available_slots',{doctorId:'1',date:future});assert(!slots.isError,JSON.stringify(slots));count++;
  assert((await call('list_available_slots',{doctorId:'1',date:'2099-01-01'})).isError);count++;
  assert((await call('find_nearby_hospitals',{x:999,y:30})).isError);count++;
  if(!live){empty=true;let result=await call('list_available_slots',{doctorId:'1',date:future});assert(!result.isError);assert.equal(JSON.parse(result.content[0].text).slots.length,0);count++;expired=true;assert((await call('list_hospital_doctors',{hospitalId:'1'})).isError);count++;await new Promise(r=>stub.close(r));assert((await call('list_hospital_doctors',{hospitalId:'1'})).isError);count++;}
  console.log(JSON.stringify({mode:live?'live-backend':'isolated-stub',checks:count,status:'PASS'}));
 }finally{for(const p of pending.values())clearTimeout(p.timer);child.kill();if(stub.listening)await new Promise(r=>stub.close(r));}
}
main().catch(e=>{console.error(e.message);process.exitCode=1;if(stub.listening)stub.close();});
