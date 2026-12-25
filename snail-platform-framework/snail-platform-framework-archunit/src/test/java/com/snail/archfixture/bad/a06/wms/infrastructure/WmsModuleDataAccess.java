package com.snail.archfixture.bad.a06.wms.infrastructure;

public class WmsModuleDataAccess {

    public WmsRepository repository() {
        return new WmsRepository();
    }
}
