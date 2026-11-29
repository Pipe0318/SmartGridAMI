import http from 'node:http';
import {readFile} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
const dir=fileURLToPath(new URL('../dist/',import.meta.url));
const allowed=new Set(['index.html','styles.css','app.js','data.js']);
const types={'.html':'text/html; charset=utf-8','.css':'text/css; charset=utf-8','.js':'text/javascript; charset=utf-8'};
const server=http.createServer(async(req,res)=>{
  const url=new URL(req.url,'http://localhost'); const file=url.pathname==='/'?'index.html':url.pathname.slice(1);
  if(!['GET','HEAD'].includes(req.method)){res.writeHead(405);res.end();return;}
  if(!allowed.has(file)){res.writeHead(404);res.end('no encontrado');return;}
  try{const bytes=await readFile(path.join(dir,file));res.writeHead(200,{'Content-Type':types[path.extname(file)],'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Content-Security-Policy':"default-src 'self'; style-src 'self'; script-src 'self'; object-src 'none'; base-uri 'none'"});res.end(req.method==='HEAD'?undefined:bytes);}
  catch{res.writeHead(404);res.end('ejecuta npm run build primero');}
});
const port=Number(process.env.PORT||5173);
server.listen(port,'127.0.0.1',()=>console.log(`dashboard local: http://127.0.0.1:${port}`));
