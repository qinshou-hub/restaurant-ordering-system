package com.restaurant.backend.report;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.restaurant.backend.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderReportLimitsTest {
  private final OrderReportRepository repository = mock(OrderReportRepository.class);
  private final OrderWorkbookWriter writer = mock(OrderWorkbookWriter.class);
  private final OrderReportService service = new OrderReportService(repository, writer);
  private final OrderQueryFilter filter = new OrderQueryFilter(null, null, null, null, null, null);

  @Test
  void tooManyOrdersFailRatherThanSilentlyTruncateAndSemaphoreIsReleased() {
    when(repository.count(filter)).thenReturn(1001L, 0L);
    assertThrows(BusinessException.class, () -> service.export(filter));
    assertThrows(BusinessException.class, () -> service.export(filter));
    verify(repository, never()).summaries(any(), anyInt(), anyInt());
    verifyNoInteractions(writer);
  }

  @Test
  void tooManyDetailRowsFailBeforeFetchingDetails() {
    when(repository.count(filter)).thenReturn(1L);
    when(repository.summaries(filter, 0, 1000))
        .thenReturn(List.of(new OrderReportRepository.Summary(1L, null, 1, 12.0, 1, "T1", null)));
    when(repository.itemCount(List.of(1L))).thenReturn(10001L);
    assertThrows(BusinessException.class, () -> service.export(filter));
    verify(repository, never()).items(anyList());
    verify(repository, never()).options(anyList());
    verifyNoInteractions(writer);
  }
}
