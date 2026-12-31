import {initializeApp,deleteApp} from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js';
import {getAuth,setPersistence,inMemoryPersistence,signInWithEmailAndPassword,signOut,
 createUserWithEmailAndPassword,signInAnonymously,reauthenticateWithCredential,EmailAuthProvider}
 from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js';
import {doc,collection,runTransaction as transaction,getDocFromServer,onSnapshot as listen,setDoc as set,updateDoc as update,
  serverTimestamp,writeBatch,getDocs,limit,query} from 'https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js';
import {checkCodes,codeOf,projectStudent,guestView,mergeMap,copies} from './privacy.mjs';

let db,auth,teachers,main,active,watch,last,revision,localMode=false,lastUse=0;
const views=new Set();
const own=(o,k)=>Object.hasOwn(o,k);
const isTeacher=()=>auth.currentUser&&own(teachers,auth.currentUser.uid);
const teacher=()=>{if(!isTeacher()||active?.role!=='teacher')throw Error('Teacher sign-in required.')};
let tail=Promise.resolve();
function serial(fn){const next=tail.then(fn);tail=next.catch(()=>{});return next}
const isMain=ref=>ref?.path==='makeeezy/sharedState';
const ALPHABET='ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
function gen(){return Array.from(crypto.getRandomValues(new Uint8Array(20)),n=>ALPHABET[n%32]).join('')}
function credentials(code,secret){
 const key=secret.toUpperCase().replace(/[\s-]/g,'');
 if(!/^CC[0-9]{4}$/.test(code)||!/^[A-HJ-NP-Z2-9]{20}$/.test(key))throw Error('Invalid activation');
 return [code.toLowerCase()+'.'+key.slice(0,6).toLowerCase()+'@access.makeeezy.invalid',key.slice(6)];
}
export function onSnapshot(ref,cb,err){
 if(!isMain(ref))return listen(ref,cb,err);
 views.add(cb);
 if(last)queueMicrotask(()=>{if(last&&views.has(cb))cb(last)});
 return ()=>views.delete(cb);
}
function broadcast(data){
 last={exists:()=>true,data:()=>structuredClone(data),metadata:{fromCache:false,hasPendingWrites:false}};
 for(const cb of views)try{cb(last)}catch(e){console.warn('View rendering',e.name)}
}
export function setup(fire,identity,ids,local=false){
 db=fire;auth=identity;teachers=ids;main=doc(db,'makeeezy','sharedState');localMode=local;
 const ready=setPersistence(auth,inMemoryPersistence);
 lastUse=Date.now();
 for(const key of Object.keys(localStorage))if(/^mk_(all_session|q_|last_seen|win|sec|att_|delseen|mgmt)/.test(key))localStorage.removeItem(key);
 sessionStorage.removeItem('mk_all_session');
 for(const type of ['pointerdown','keydown','touchstart'])addEventListener(type,()=>{if(active && Date.now()-lastUse>1800000)logout();else lastUse=Date.now()},{passive:true,capture:true});
 setInterval(()=>{if(active&&(Date.now()-lastUse>1800000||Date.now()>active.expiry))logout()},15000);
 window.addEventListener('pageshow',e=>{if(e.persisted)location.reload()});
 return ready;
}
export async function logout(){
 if(watch)watch();watch=null;active=null;last=null;revision=null;
 for(const k of Object.keys(sessionStorage))if(k.startsWith('mk_'))sessionStorage.removeItem(k);
 localStorage.removeItem('mk_all_session');
 document.body.style.visibility='hidden';
 try{await signOut(auth)}finally{location.replace(location.pathname)}
}
export async function guest(){
 if(auth.currentUser)return auth.currentUser;
 const x=await signInAnonymously(auth);return x.user;
}
export async function login(kind,user,password){
 if(active)throw Error('Please sign out first.');
 const isStaff=kind==='teacher',code=codeOf(user.trim());
 const [email,secret]=isStaff?[user.trim(),password]:credentials(code,password);
 try{
  const {user:u}=await signInWithEmailAndPassword(auth,email,secret);
  if(isStaff!==!!isTeacher())throw Error('Incorrect account role');
  const ref=isStaff?main:doc(db,'studentViews',code);
  const snap=await getDocFromServer(ref);
  if(!snap.exists())throw Error('Profile not provisioned');
  const data=snap.data();
  if(!isStaff&&(data.code!==code||data.fees?.length!==1||data.fees[0].code!==code))throw Error('Profile mismatch');
  if(kind==='monthly'&&(!data.monthlyTestEnabled||!data.monthlyRecords?.length))throw Error('Monthly result is unavailable.');
  active={role:kind,expiry:Date.now()+8*3600000,...(isStaff?{user:teachers[u.uid]}:{code,phone:code,pinOk:true})};
  lastUse=Date.now();sessionStorage.setItem('mk_all_session',JSON.stringify(active));
  revision=data.v2Revision||0;
  broadcast(data);
  watch=listen(ref,s=>{
    if(s.metadata.hasPendingWrites||s.metadata.fromCache)return;
    if(!s.exists()||auth.currentUser?.uid!==u.uid)return logout();
    const fresh=s.data();revision=fresh.v2Revision||0;broadcast(fresh);
  },()=>logout());
  return active;
 }catch(e){active=null;await signOut(auth).catch(()=>{});throw e}
}
export function clearScreen(){broadcast(guestView())}

function writeChanges(t,old,state,reason){
 const codes=checkCodes(state),before=checkCodes(old);
 const oldCopies=copies(old),newCopies=copies(state);
 const id=doc(collection(db,'historyV2'));
 const revision=(old.v2Revision||0)+1;
 const next={...state,v2Revision:revision,v2Actor:auth.currentUser.uid,v2History:id.id};
 const writes=codes.length+2*before.filter(c=>!codes.includes(c)).length+oldCopies.size+newCopies.size+2;
 if(writes>450)throw Error('Register exceeds one safe write. Contact the administrator.');
 t.set(id,{state:old,actor:auth.currentUser.uid,at:serverTimestamp(),reason,revision});
 t.set(main,next);
 for(const code of codes){
  const value=projectStudent(next,code);
  const prev=before.includes(code)?projectStudent(old,code):null;
  if(reason==='sync'||!old.v2Revision||JSON.stringify(prev)!==JSON.stringify(value))
    t.set(doc(db,'studentViews',code),value);
 }
 for(const code of before)if(!codes.includes(code)){
   t.set(doc(db,'studentLinks',code),{uid:'revoked',enabled:false});
   t.set(doc(db,'studentViews',code),{code,disabled:true});
 }
 for(const [id,code] of newCopies)t.set(doc(db,'copyLinks',id),{code,enabled:true});
 for(const [id,code] of oldCopies)if(!newCopies.has(id))t.set(doc(db,'copyLinks',id),{code,enabled:false});
 return revision;
}
function patch(old,items){
 const next=structuredClone(old);
 for(const [path,v] of Object.entries(items)){
  const parts=path.split('.');
  if(parts.some(x=>['__proto__','constructor','prototype'].includes(x)))throw Error('Invalid path');
  let obj=next;
  for(const p of parts.slice(0,-1)){obj[p]??={};obj=obj[p]}
  if(v?._methodName==='deleteField')delete obj[parts.at(-1)];else obj[parts.at(-1)]=v;
 }
 return next;
}
function commit(fn,reason='edit',expected=revision){
 teacher();
 return serial(async()=>{
  const result=await transaction(db,async t=>{
    const snap=await t.get(main);
    if(!snap.exists())throw Error('No existing register. Operation stopped.');
    const old=snap.data();
    if(expected!==(old.v2Revision||0))throw Error('Register has changed. Refresh before saving again.');
    const next=await fn(structuredClone(old));
    if(!next)return null;
    return writeChanges(t,old,next,reason);
  });
  if(result!==null)revision=Math.max(result,revision||0);
 }).catch(e=>{if(e.code==='aborted'||/Register has changed/.test(e.message))alert('Another change was saved first. Refresh and review.');throw e});
}
export function setDoc(ref,value,options){
 if(isMain(ref))return commit(s=>mergeMap(s,value));
 if(ref.parent.id==='attendance'&&isTeacher())return attendance(ref,value,false);
 return options?set(ref,value,options):set(ref,value);
}
export function updateDoc(ref,value){
 if(isMain(ref))return commit(s=>patch(s,value));
 if(ref.parent.id==='attendance'&&isTeacher())return attendance(ref,value,true);
 return update(ref,value);
}
async function attendance(ref,value,asPatch){
 teacher();return transaction(db,async t=>{
  const prior=await t.get(ref),before=prior.data()||{d:{}};
  const next=asPatch?patch(before,value):mergeMap(before,value);
  const log=doc(collection(db,'attendanceHistoryV2'));
  t.set(log,{actor:auth.currentUser.uid,at:serverTimestamp(),code:ref.id,state:before});
  t.set(ref,{...next,history:log.id});
 });
}
export function runTransaction(_,fn){
 return commit(async old=>{
  let result=null;
  await fn({get:async ref=>{if(!isMain(ref))throw Error('Unexpected register');return{data:()=>structuredClone(old)}},
    update:(ref,v)=>{if(!isMain(ref))throw Error('Unexpected update');result=patch(old,v)}});
  return result;
 },'review');
}
export async function recheck(password){
 teacher();
 const u=auth.currentUser;
 await reauthenticateWithCredential(u,EmailAuthProvider.credential(u.email,password));
}
export async function issue(code,staffPassword){
 teacher();await recheck(staffPassword);
 if(!checkCodes(last.data()).includes(code))throw Error('Invalid student.');
 const key=gen(),[email,secret]=credentials(code,key);
 const secondary=initializeApp(auth.app.options,'issue-'+crypto.randomUUID());
 try{
   const a=getAuth(secondary);
   if(localMode){
     const {connectAuthEmulator}=await import('https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js');
     connectAuthEmulator(a,'http://127.0.0.1:17323',{disableWarnings:true});
   }
   await setPersistence(a,inMemoryPersistence);
   const {user}=await createUserWithEmailAndPassword(a,email,secret);
   await transaction(db,async t=>{
     const s=(await t.get(main)).data();
     if(!checkCodes(s).includes(code))throw Error('Student no longer registered');
     t.set(doc(db,'studentLinks',code),{uid:user.uid,enabled:true});
     t.set(doc(db,'studentViews',code),projectStudent(s,code));
     t.set(doc(collection(db,'eventsV2')),{actor:auth.currentUser.uid,action:'issue',at:serverTimestamp(),code});
   });
   await signOut(a).catch(()=>{});
   return key.match(/.{4}/g).join('-');
 }finally{await deleteApp(secondary)}
}
export function synchronize(){return commit(s=>s,'sync')}
export function attachCopy(id,source,code,upload){
 return commit(s=>{
   const rows=s.monthlyRecords.filter(r=>String(r.id)===id&&r.code===code&&r.copy===source);
   if(rows.length!==1||!source.startsWith('drive:'))throw Error('Review copy owner.');
   Object.assign(rows[0],upload);
   return s;
 });
}
export async function revoke(code,password){
 teacher();await recheck(password);
 if(!checkCodes(last.data()).includes(code))throw Error('Unknown student');
 const batch=writeBatch(db);
 batch.set(doc(db,'studentLinks',code),{uid:'revoked',enabled:false});
 batch.set(doc(collection(db,'eventsV2')),{actor:auth.currentUser.uid,action:'revoke',at:serverTimestamp(),code});
 await batch.commit();
}
export async function recent(){
 teacher();
 const {orderBy}=await import('https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js');
 return (await getDocs(query(collection(db,'historyV2'),orderBy('revision','desc'),limit(15)))).docs.map(s=>s.data());
}
export async function restoreStudent(row,code,password){
 teacher();await recheck(password);
 return commit(s=>{
   if(checkCodes(s).includes(code))throw Error('A current record exists. Nothing was replaced.');
   const old=row.state.fees.find(x=>codeOf(x.code)===code);
   if(!old)throw Error('Record not present.');
   s.fees.push(old);
   for(const [k,key] of [['marks','studentCode'],['monthlyRecords','code']]){
     s[k]??=[];
     const ids=new Set(s[k].map(x=>String(x.id)));
     for(const item of row.state[k]||[])if(codeOf(item[key]||item.phone)===code&&!ids.has(String(item.id)))s[k].push(item);
   }
   return s;
 },'restore');
}
