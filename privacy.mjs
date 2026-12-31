// No profile data comes from localStorage. Use the same projections on teacher writes and migration.
const allowed=(object, names)=>Object.fromEntries(names.filter(k=>Object.hasOwn(object||{},k)).map(k=>[k,object[k]]));
export const codeOf=value=>String(value||'').trim().toUpperCase().replace(/^(MM|MK)(?=\d+$)/,'CC');
export function checkCodes(state){
 if(!Array.isArray(state.fees))throw Error('Missing student register');
 const codes=state.fees.map(x=>codeOf(x.code));
 if(new Set(codes).size!==codes.length||codes.some(c=>!/^CC[0-9]{4}$/.test(c)))throw Error('Missing or duplicate student codes. Nothing was saved.');
 return codes;
}
export const canTake=(site,key,code)=>String(site?.access?.[key]||'').split(/[\s,;]+/).map(codeOf).includes(code);
export function projectStudent(s,code){
 const fee=s.fees.find(f=>codeOf(f.code)===code);
 if(!fee)throw Error('Unknown student');
 const profile=allowed(fee,['name','cls','amount','status','paidMonth','paidAt','payMode','approvedBy','paidByPartner','addedBy']);
 profile.code=code;
 profile.receipts=(fee.receipts||[]).map(r=>allowed(r,['month','no','amount','date','mode','by','paidAt','paidByPartner']));
 const marks=(s.marks||[]).filter(m=>codeOf(m.studentCode)===code).map(m=>({...allowed(m,['id','subject','date','absent','obtained','total','pdObtained','pdTotal','remark','addedBy']),studentCode:code}));
 const month=receiptMonth();
 const paid=new Set(s.fees.filter(f=>f.status==='Paid'&&(f.paidMonth||'2026-12')===month).map(f=>codeOf(f.code)));
 const results=(s.monthlyRecords||[]).filter(r=>paid.has(codeOf(r.code||r.phone))&&r.total>0)
  .sort((a,b)=>b.score/b.total-a.score/a.total||b.score-a.score);
 const average=results.length>=3?Math.round(results.reduce((a,x)=>a+x.score/x.total*100,0)/results.length):null;
 const monthly=(s.monthlyRecords||[]).filter(r=>codeOf(r.code||r.phone)===code)
  .map(r=>({...allowed(r,['name','cls','id','date','score','total','parts','addedBy','feedback']),
    ...(String(r.copy||'').startsWith('drive:')?{needsTransfer:true}:allowed(r,['copy'])),
    rank:results.indexOf(r)+1,cohort:results.length,average,rankMonth:month,code,phone:code}));
 const ranking=s.fees.filter(f=>f.cls===fee.cls&&paid.has(codeOf(f.code))).map(f=>{
  const a=(s.marks||[]).filter(m=>codeOf(m.studentCode)===codeOf(f.code)&&!m.absent);
  const score=a.reduce((sum,m)=>sum+50*(Number(m.obtained||0)/(m.total||30)+Number(m.pdObtained||0)/(m.pdTotal||20)),0);
  return {student:f,points:Number((score/(a.length||1)).toFixed(1)),tests:a.length};
 }).sort((a,b)=>b.points-a.points||b.tests-a.tests);
 profile.classRank=ranking.findIndex(x=>x.student===fee)+1;
 profile.rankMonth=month;
 const site=s.addon_site||{};
 const view=allowed(site,['live','liveSince','courseOn']);
 view.buttons=Object.fromEntries(Object.entries(site.buttons||{}).filter(([id])=>!site.access?.['btn_'+id]||canTake(site,'btn_'+id,code))
   .map(([id,v])=>[id,allowed(v,['name','place','fields'])]));
 view.access={};
 if(canTake(site,'course',code)){
  view.access.course=code;
  if(site.courseOn&&typeof site.list==='string')view.list=site.list;
  view.lists=Object.fromEntries(Object.entries(site.lists||{}).filter(([,v])=>v?.on).map(([k,v])=>[k,allowed(v,['on','list','name','title'])]));
 }
 return {code,fees:[profile],marks,monthlyRecords:monthly,monthlyTestEnabled:!!s.monthlyTestEnabled,
  notices:(s.notices||[]).map(n=>allowed(n,['id','title','message','by','createdAt'])),
  customSections:(s.customSections||[]).filter(x=>!site.access?.['leg_'+(x.id||x.title)]||canTake(site,'leg_'+(x.id||x.title),code)),
  addon_site:view};
}
export function copies(s){
 const map=new Map();
 for(const r of s.monthlyRecords||[]){
  if(!r.copy||String(r.copy).startsWith('drive:'))continue;
  if(!/^[\w-]{1,180}$/.test(r.copy)||!(Number(r.parts)>=1&&r.parts<=80))throw Error('Review test copy metadata.');
  const code=codeOf(r.code||r.phone);
  if(!/^CC[0-9]{4}$/.test(code))throw Error('Review test copy owner.');
  for(let i=0;i<r.parts;i++){
   const key=r.copy+'_'+i;
   if(map.has(key)&&map.get(key)!==code)throw Error('Conflicting test copy owner');
   map.set(key,code);
  }
 }
 return map;
}
export function receiptMonth(){
 return new Date(Date.now()+19800000).toISOString().slice(0,7);
}
export function guestView(){
 return {fees:[],marks:[],monthlyRecords:[],notices:[],monthlyTestEnabled:true,customSections:[],addon_site:{}};
}
export function mergeMap(base,update){
 const o={...base};
 for(const [k,v] of Object.entries(update)){
  if(['__proto__','prototype','constructor'].includes(k))throw Error('Invalid field');
  o[k]=v&&Object.getPrototypeOf(v)===Object.prototype?mergeMap(o[k],v):v;
 }
 return o;
}
