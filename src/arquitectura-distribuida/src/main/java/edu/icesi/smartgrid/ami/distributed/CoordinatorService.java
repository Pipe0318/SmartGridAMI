package edu.icesi.smartgrid.ami.distributed;

import ami.p4v1.*;
import com.zeroc.Ice.Current;
import java.util.UUID;

/** Master assigns durable jobs; workers keep C2/C3 computation in independent processes. */
public final class CoordinatorService implements WorkCoordinator {
    private final Store store;
    public CoordinatorService(Store store){this.store=store;}
    static Task wire(Store.Job job){return job==null?new Task(false,"","","","","",0):new Task(true,job.id(),job.run(),job.kind(),job.payload(),job.token().toString(),job.attempts());}
    static Store.Job local(Task job){return new Store.Job(job.id,job.run,job.kind,job.payload,UUID.fromString(job.token),job.attempts);}
    @FunctionalInterface interface Work<T>{T execute() throws Exception;}
    private static <T>T call(Work<T> work){try{return work.execute();}catch(Exception e){throw new com.zeroc.Ice.UnknownException(e.getClass().getSimpleName());}}
    @Override public Task claim(String queue,Current c){if(!queue.equals("annual")&&!queue.equals("realtime"))throw new com.zeroc.Ice.UnknownException("INVALID_QUEUE");return call(()->wire(store.claim(queue)));}
    @Override public boolean renew(Task task,Current c){return call(()->store.renew(local(task)));}
    @Override public boolean complete(Task task,String result,boolean notify,Current c){return call(()->store.complete(local(task),result,notify));}
    @Override public void fail(Task task,boolean permanent,String code,Current c){call(()->{store.fail(local(task),permanent,code);return null;});}
}
