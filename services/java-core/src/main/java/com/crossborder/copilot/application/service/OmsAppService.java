package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingResponse;
import java.util.List;

/**
 * DDD 应用层接口 · OMS 工单查询与 SKU 映射释放用例。
 */
public interface OmsAppService {

    List<ExceptionTicketDto> listTickets(String platformFilter);

    OrderFulfillmentContext getOrderFulfillmentContext(String orderNo);

    ResolveMappingResponse resolveUnmappedSku(ResolveMappingRequest request);
}
