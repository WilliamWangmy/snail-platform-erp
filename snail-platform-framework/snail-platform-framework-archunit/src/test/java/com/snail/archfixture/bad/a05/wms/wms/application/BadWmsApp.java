package com.snail.archfixture.bad.a05.wms.wms.application;

import com.snail.archfixture.bad.a05.wms.tms.api.TmsView;
import com.snail.archfixture.bad.a05.wms.tms.domain.TmsOrder;
import com.snail.archfixture.bad.a05.wms.tms.infrastructure.TmsInternal;
import com.snail.archfixture.bad.a05.wms.wms.domain.WmsOrder;

public class BadWmsApp {

    public WmsOrder ownOrder;

    public TmsOrder foreignDomain;

    public TmsInternal foreignInternal;

    public TmsView allowedContract;
}
