package com.crossborder.copilot.application.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.domain.model.FulfillmentOrder;
import com.crossborder.copilot.domain.repository.DistributedLockPort;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderResponse;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OmsRerouteAppServiceImplTest {

    @Mock
    private OmsOrderRepository omsOrderRepository;

    @Mock
    private DistributedLockPort lockPort;

    @InjectMocks
    private OmsRerouteAppServiceImpl service;

    @Test
    void rerouteOrder_shouldReplayIdempotentlyWithoutMutatingInventoryWhenKeyAlreadyExecuted() {
        ExceptionTicketDto executedTicket = new ExceptionTicketDto(
                2L, "TTS-88312", "TTS-88312", "TIKTOK", "SURCHARGE", "title", "summary",
                "thread_88312", "diagnosis", null, new BigDecimal("26.30"), "EXECUTED",
                "key-tts-001", "ops-lead", 13800);
        OrderRecord order = new OrderRecord(
                2L, "TTS-88312", "TIKTOK", "US", "TT-1", Instant.now(),
                "US", "99701", "US_REMOTE_AK", 1L, "US_WEST_LA", "FEDEX_HOME",
                new BigDecimal("42.20"), new BigDecimal("299.00"), "ALLOCATED", null, 1);

        when(omsOrderRepository.findTicketByIdempotencyKey("key-tts-001")).thenReturn(Optional.of(executedTicket));
        when(omsOrderRepository.findFulfillmentOrderByNo("TTS-88312"))
                .thenReturn(Optional.of(new FulfillmentOrder(order, List.of())));

        RerouteOrderResponse response = service.rerouteOrder("TTS-88312", new RerouteOrderRequest(
                "US_WEST_LA", "FEDEX_HOME", new BigDecimal("42.20"),
                "key-tts-001", "ops-lead", "TTS-88312"));

        assertThat(response.idempotentReplay()).isTrue();
        assertThat(response.newCarrierCode()).isEqualTo("FEDEX_HOME");
        verify(lockPort, never()).executeWithOrderedLocks(anyCollection(), any());
        verify(omsOrderRepository, never()).reserveInventory(any(), any(), any(Integer.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rerouteOrder_shouldAcquireLexicographicallySortedLockKeysAndUpdateOrderAndStock() {
        OrderRecord order = new OrderRecord(
                1L, "AMZ-90421", "AMAZON", "US", "114-1", Instant.now(),
                "US", "90015", "US_WEST", 1L, "US_WEST_LA", "UPS_GROUND",
                new BigDecimal("46.30"), new BigDecimal("389.00"), "EXCEPTION", "OUT_OF_STOCK", 0);
        List<OrderItemDto> items = List.of(
                new OrderItemDto(1L, "CHAIR-GAME-V2", "AMZ-GAME-V2", 1, new BigDecimal("14"), new BigDecimal("78"), new BigDecimal("65"), new BigDecimal("36"), new BigDecimal("200"), new BigDecimal("78")),
                new OrderItemDto(2L, "CHAIR-ERG-09", "AMZ-ERG-09", 1, new BigDecimal("11"), new BigDecimal("72"), new BigDecimal("62"), new BigDecimal("34"), new BigDecimal("189"), new BigDecimal("72")));

        when(omsOrderRepository.findTicketByIdempotencyKey("key-amz-001")).thenReturn(Optional.empty());
        when(omsOrderRepository.findFulfillmentOrderByNo("AMZ-90421"))
                .thenReturn(Optional.of(new FulfillmentOrder(order, items)));
        when(omsOrderRepository.findWarehouseIdByCode("US_EAST_NJ")).thenReturn(Optional.of(2L));
        when(lockPort.executeWithOrderedLocks(anyCollection(), any())).thenAnswer(invocation -> {
            Supplier<?> action = invocation.getArgument(1);
            return action.get();
        });
        when(omsOrderRepository.reserveInventory(2L, "CHAIR-ERG-09", 1)).thenReturn(1);
        when(omsOrderRepository.reserveInventory(2L, "CHAIR-GAME-V2", 1)).thenReturn(1);
        when(omsOrderRepository.updateOrderRerouteOptimistic(1L, 0, 2L, "UPS_GROUND", new BigDecimal("31.50"))).thenReturn(1);
        when(omsOrderRepository.findWarehouseStocksBySkus(any())).thenReturn(List.of(
                new WarehouseStockView(2L, "US_EAST_NJ", "美东新泽西仓", "CHAIR-GAME-V2", 34, 4, 60, 42)));

        RerouteOrderResponse response = service.rerouteOrder("AMZ-90421", new RerouteOrderRequest(
                "US_EAST_NJ", "UPS_GROUND", new BigDecimal("31.50"),
                "key-amz-001", "ops-lead", "AMZ-90421"));

        ArgumentCaptor<Collection<String>> lockCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(lockPort).executeWithOrderedLocks(lockCaptor.capture(), any());
        List<String> keysPassed = new ArrayList<>(lockCaptor.getValue());

        assertThat(keysPassed).containsExactly("2:CHAIR-ERG-09", "2:CHAIR-GAME-V2");
        assertThat(response.idempotentReplay()).isFalse();
        assertThat(response.newStatus()).isEqualTo("ALLOCATED");
        assertThat(response.savedUsd()).isEqualByComparingTo("14.80");
        verify(omsOrderRepository).markTicketExecuted("AMZ-90421", "key-amz-001", "ops-lead", new BigDecimal("14.80"));
    }

    @Test
    void rerouteOrder_shouldFailWithConflictWhenOptimisticLockFails() {
        OrderRecord order = new OrderRecord(
                2L, "TTS-88312", "TIKTOK", "US", "TT-1", Instant.now(),
                "US", "99701", "US_REMOTE_AK", 1L, "US_WEST_LA", "UPS_GROUND",
                new BigDecimal("68.50"), new BigDecimal("299.00"), "EXCEPTION", "SURCHARGE", 0);
        List<OrderItemDto> items = List.of(
                new OrderItemDto(3L, "HOME-DESK-140", "TTS-140", 1, new BigDecimal("18.5"), new BigDecimal("128"), new BigDecimal("62"), new BigDecimal("18"), new BigDecimal("299"), new BigDecimal("118")));

        when(omsOrderRepository.findTicketByIdempotencyKey("key-tts-conflict")).thenReturn(Optional.empty());
        when(omsOrderRepository.findFulfillmentOrderByNo("TTS-88312"))
                .thenReturn(Optional.of(new FulfillmentOrder(order, items)));
        when(omsOrderRepository.findWarehouseIdByCode("US_WEST_LA")).thenReturn(Optional.of(1L));
        when(lockPort.executeWithOrderedLocks(anyCollection(), any())).thenAnswer(invocation -> {
            Supplier<?> action = invocation.getArgument(1);
            return action.get();
        });
        when(omsOrderRepository.reserveInventory(1L, "HOME-DESK-140", 1)).thenReturn(1);
        when(omsOrderRepository.updateOrderRerouteOptimistic(2L, 0, 1L, "FEDEX_HOME", new BigDecimal("42.20"))).thenReturn(0);

        assertThatThrownBy(() -> service.rerouteOrder("TTS-88312", new RerouteOrderRequest(
                "US_WEST_LA", "FEDEX_HOME", new BigDecimal("42.20"),
                "key-tts-conflict", "ops-lead", "TTS-88312")))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("concurrently modified");
    }
}
