package com.crossborder.copilot.service;

import com.crossborder.copilot.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingResponse;
import java.util.List;

public interface OmsService {

    List<ExceptionTicketDto> listTickets(String platformFilter);

    OrderFulfillmentContext getOrderFulfillmentContext(String orderNo);

    ResolveMappingResponse resolveUnmappedSku(ResolveMappingRequest request);
}
