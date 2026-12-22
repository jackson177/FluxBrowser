'use strict';
// Run from the Flux root. Inputs and output APKs stay outside the source tree.
const fs=require('node:fs'), path=require('node:path'), z=require('node:zlib'), crypto=require('node:crypto');
const check=(x,msg)=>{ if(!x) throw Error(msg); };
const sha=data=>crypto.createHash('sha256').update(data).digest('hex');
const pins={
  'arm64-v8a':'7a020fc4f1a169a89663b1343d4ccc7d7c377f0e1ae504b48417b67926bbdbab',
  'armeabi-v7a':'52e6be74c84e96db195ae203cb8ffb06b6674b355ad4c98c8cb5a99130c8d9e4',
  'x86_64':'9e9fc58d7da57949817630b35de013f8093aca5458734926f0661bc43f0465b7'
};
function zip(file) {
  const b=fs.readFileSync(file), e=b.lastIndexOf(Buffer.from('504b0506','hex'));
  check(e>=0 && e+22===b.length,'Expected ZIP32 with no comment');
  const start=b.readUInt32LE(e+16),entries=new Map();
  let c=start;
  for(let n=b.readUInt16LE(e+10);n>0;n--) {
    check(b.readUInt32LE(c)===0x02014b50,'Bad central directory');
    const o=b.readUInt32LE(c+42), nameLen=b.readUInt16LE(c+28);
    const name=b.toString('utf8',c+46,c+46+nameLen);
    check(b.readUInt32LE(o)===0x04034b50 && !entries.has(name),'Bad local entry');
    const from=o+30+b.readUInt16LE(o+26)+b.readUInt16LE(o+28), size=b.readUInt32LE(c+20);
    entries.set(name,{name,o,c,from,size,method:b.readUInt16LE(c+10),crc:b.readUInt32LE(c+16),
        length:b.readUInt32LE(c+24),raw:b.subarray(from,from+size)});
    c+=46+nameLen+b.readUInt16LE(c+30)+b.readUInt16LE(c+32);
  }
  check(c===e,'Broken ZIP');
  return {b,e,start,entries};
}
const [mode,abi,aarFile,apkFile,dest]=process.argv.slice(2);
const aar=zip(aarFile), apk=zip(apkFile), omni='assets/omni.ja';
check(sha(aar.b)===pins[abi],'Unexpected GeckoView archive for '+abi);
const src=aar.entries.get(omni),target=apk.entries.get(omni);
const data=src.method===8?z.inflateRawSync(src.raw):src.raw;
check(target.method===0 && data.length===src.length && z.crc32(data)===src.crc,'Unexpected omni.ja encoding');
if(mode==='prepare') {
  const {b}=apk,delta=data.length-target.size;
  check(!(b.readUInt16LE(target.o+6)&8),'Unexpected data descriptor');
  for(const p of [target.o+14,target.c+16]){
    b.writeUInt32LE(src.crc,p);
    b.writeUInt32LE(data.length,p+4);
    b.writeUInt32LE(data.length,p+8);
  }
  for(const item of apk.entries.values()) if(item.o>target.o)b.writeUInt32LE(item.o+delta,item.c+42);
  b.writeUInt32LE(apk.start+delta,apk.e+16);
  fs.writeFileSync(dest,Buffer.concat([b.subarray(0,target.from),data,b.subarray(target.from+target.size)]));
} else if(mode==='list') {
  for(const item of Array.from(apk.entries.values()).sort((a,b)=>a.from-b.from))
    if(item.size>100000 || item.name.startsWith('lib/')) console.log(item.name,item.from,item.method,item.size);
} else if(mode==='plan') {
  makePlan();
} else throw Error('Specify prepare or plan');

function makePlan() {
  check(data.equals(target.raw),'Wrong omni.ja');
  const folder=path.join('recipes','engine');
  fs.mkdirSync(folder,{recursive:true});
  const out=['FLUX22',abi,String(aar.b.length),pins[abi],String(apk.b.length),sha(apk.b)];
  let pos=0,native=0;
  function literal(end) {
    if(end<=pos) return;
    const buf=apk.b.subarray(pos,end), id=sha(buf);
    const name=path.join(folder,id+'.bin');
    if(!fs.existsSync(name)) fs.writeFileSync(name,z.gzipSync(buf,{level:9}));
    out.push('L '+buf.length+' '+id);
    pos=end;
  }
  for(const t of Array.from(apk.entries.values()).sort((a,b)=>a.from-b.from)) {
    if(t.name.startsWith('lib/')) {
      const j=aar.entries.get('jni/'+t.name.slice(4));
      check(t.name.startsWith('lib/'+abi+'/') && j && t.raw.equals(j.raw),'Library mismatch '+t.name);
      literal(t.o);
      literal(t.from);
      out.push('R '+t.size+' '+j.from);
      pos=t.from+t.size;
      native++;
    } else if(t.name.startsWith("assets/crests/") && t.method===0) {
      const name=t.name.slice(7);
      check(t.raw.equals(fs.readFileSync(t.name)),"Unexpected image");
      literal(t.from);
      out.push("A "+t.size+" "+name);
      pos=t.from+t.size;
    } else if(t===target) {
      literal(t.o);
      literal(t.from);
      out.push('O '+t.size+' 0');
      pos=t.from+t.size;
    } else if(t.name.endsWith('.dex') || t.name==='resources.arsc') {
      literal(t.from);literal(t.from+t.size);
    } else if(t.name==='assets/adaway.txt' || t.name==='AndroidManifest.xml') literal(t.o);
  }
  check(native===15,'Incomplete engine');
  literal(apk.start);
  literal(apk.b.length);
  fs.writeFileSync(path.join(folder,abi+'.plan'),out.join('\n')+'\n');
  console.log('Verified all '+native+' libraries and generated plan for '+abi,sha(apk.b));
}
