package edu.icesi.smartgrid.ami.distributed;

public interface WorkQueue {
    Store.Job claim(String queue) throws Exception;
    boolean renew(Store.Job job) throws Exception;
    boolean complete(Store.Job job, String result, boolean notify) throws Exception;
    void fail(Store.Job job, boolean permanent, String code) throws Exception;
}
