package com.snail.archfixture.bad.a06.order.application;

import com.snail.archfixture.bad.a06.order.infrastructure.OrderPersistenceGateway;
import com.snail.archfixture.bad.a06.wms.infrastructure.WmsJdbcTemplate;
import com.snail.archfixture.bad.a06.wms.infrastructure.WmsModuleDataAccess;
import com.snail.archfixture.bad.a06.wms.infrastructure.WmsRepository;

import javax.sql.DataSource;

public class BadOrderApp {

    public OrderPersistenceGateway ownGateway;

    public DataSource ownDataSource;

    public WmsRepository wmsRepository;

    public WmsJdbcTemplate wmsJdbcTemplate;

    public WmsModuleDataAccess wmsModuleDataAccess;

    public static class InnerRepository {
    }
}
