package com.crossborder.copilot.service;

import com.crossborder.copilot.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.dto.OmsDtos.RerouteOrderResponse;

public interface OmsRerouteService {

    RerouteOrderResponse rerouteOrder(String orderNo, RerouteOrderRequest request);
}
