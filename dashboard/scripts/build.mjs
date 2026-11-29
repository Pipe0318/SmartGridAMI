import {cp,rm,readdir} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import {execFileSync} from 'node:child_process';
import path from 'node:path';
const root=fileURLToPath(new URL('../',import.meta.url));
const src=path.join(root,'public'), dest=path.join(root,'dist');
for(const file of await readdir(src)) if(file.endsWith('.js')) execFileSync(process.execPath,['--check',path.join(src,file)],{stdio:'inherit'});
await rm(dest,{recursive:true,force:true});await cp(src,dest,{recursive:true});
console.log('dashboard compilado: dist/');
