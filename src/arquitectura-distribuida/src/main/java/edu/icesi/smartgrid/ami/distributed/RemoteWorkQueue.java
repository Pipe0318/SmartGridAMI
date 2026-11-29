package edu.icesi.smartgrid.ami.distributed;

import ami.p4v1.WorkCoordinatorPrx;

public final class RemoteWorkQueue implements WorkQueue,AutoCloseable {
    private final com.zeroc.Ice.Communicator communicator=com.zeroc.Ice.Util.initialize();
    private final WorkCoordinatorPrx proxy;
    public RemoteWorkQueue(String reference){proxy=WorkCoordinatorPrx.uncheckedCast(communicator.stringToProxy(reference)).ice_invocationTimeout(10000);}
    @Override public Store.Job claim(String queue){var task=proxy.claim(queue);return task.present?CoordinatorService.local(task):null;}
    @Override public boolean renew(Store.Job job){return proxy.renew(CoordinatorService.wire(job));}
    @Override public boolean complete(Store.Job job,String result,boolean notify){return proxy.complete(CoordinatorService.wire(job),result,notify);}
    @Override public void fail(Store.Job job,boolean permanent,String code){proxy.fail(CoordinatorService.wire(job),permanent,code);}
    @Override public void close(){communicator.close();}
}
