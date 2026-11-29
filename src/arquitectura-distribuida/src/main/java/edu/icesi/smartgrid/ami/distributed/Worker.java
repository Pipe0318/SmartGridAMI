package edu.icesi.smartgrid.ami.distributed;

import java.util.*;
import java.util.concurrent.*;

/** Bounded producer-consumer queue and reusable thread pool in every worker replica. */
public final class Worker {
    private final WorkQueue store;
    private final Config config;
    private final AnnualEngine annual;
    private final Properties catalog=new Properties();
    public Worker(WorkQueue store,Config config,AnnualEngine annual)throws Exception{
        this.store=store;this.config=config;this.annual=annual;
        String path=Config.env("AMI_EVENT_CATALOG","");
        try(var input=path.isBlank()?Worker.class.getResourceAsStream("/events-demo.properties"):java.nio.file.Files.newInputStream(java.nio.file.Path.of(path))){if(input==null)throw new IllegalStateException("Falta catalogo");catalog.load(input);}
    }
    public void run(String queue)throws Exception{
        if(!Set.of("annual","realtime").contains(queue))throw new IllegalArgumentException("Cola invalida");
        if(queue.equals("annual")&&annual==null)throw new IllegalStateException("Falta fuente R7");
        int threads=Integer.parseInt(Config.env("AMI_WORKER_THREADS","2")),capacity=Integer.parseInt(Config.env("AMI_WORKER_PENDING","16"));
        if(threads<1||threads>64||capacity<1||capacity>10000)throw new IllegalArgumentException("Limites de worker invalidos");
        var slots=new Semaphore(threads+capacity);
        try(var pool=new ThreadPoolExecutor(threads,threads,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(capacity));var heartbeat=Executors.newSingleThreadScheduledExecutor()){
            while(!Thread.currentThread().isInterrupted()){
                slots.acquire();Store.Job job;
                try{job=store.claim(queue);}catch(Exception e){slots.release();System.err.println("Coordinador no disponible");Thread.sleep(1000);continue;}
                if(job==null){slots.release();Thread.sleep(200);continue;}
                var renewal=heartbeat.scheduleAtFixedRate(()->{try{store.renew(job);}catch(Exception e){System.err.println("No se pudo renovar lease");}},Math.max(1,config.leaseSeconds()/3),Math.max(1,config.leaseSeconds()/3),TimeUnit.SECONDS);
                try{pool.execute(()->{try{process(job);}finally{renewal.cancel(false);slots.release();}});}
                catch(RejectedExecutionException rejected){renewal.cancel(false);slots.release();store.fail(job,false,"LOCAL_BACKPRESSURE");}
            }
        }
    }
    private void process(Store.Job job){
        try{
            var envelope=Json.read(job.payload());String result;
            if(job.kind().equals("ANNUAL")){result=annual.calculate(Json.write(envelope.get("request")),Json.text(envelope,"circuitId"));Json.read(result);}
            else{
                var payload=envelope.get("payload");String code=Json.text(payload,job.kind().equals("FIELD")?"reportKind":"eventCode");
                String rule=catalog.getProperty((job.kind().equals("FIELD")?"field.":"telemetry.")+code);
                String[] fields=rule==null?new String[]{"UNCLASSIFIED","","UNKNOWN"}:rule.split("\\|",-1);
                result=Json.write(Map.of("messageId",job.id(),"runId",job.run(),"kind",job.kind(),"payload",payload,"recognized",rule!=null,
                        "category",fields[0],"priority",fields.length>1?fields[1]:"","state",fields.length>2?fields[2]:"UNKNOWN","policy","CONFIGURED_EVENT_CATALOG"));
            }
            if(!store.complete(job,result,true))System.err.println("Resultado descartado por fencing");
        }catch(Exception e){try{store.fail(job,e instanceof IllegalArgumentException,e instanceof IllegalArgumentException?"INVALID_JOB":"PROCESSING_FAILURE");}catch(Exception ignored){System.err.println("El lease permitira recuperar el trabajo");}System.err.println("Worker: "+e.getClass().getSimpleName());}
    }
}
