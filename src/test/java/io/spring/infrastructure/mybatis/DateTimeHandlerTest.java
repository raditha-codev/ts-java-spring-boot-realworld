package io.spring.infrastructure.mybatis;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.Calendar;
import org.joda.time.DateTime;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class DateTimeHandlerTest {
  private final DateTimeHandler handler = new DateTimeHandler();
  private final DateTime time = new DateTime(2024, 1, 2, 3, 4, 5);

  @Test
  public void should_set_timestamp_parameter_in_utc() throws Exception {
    PreparedStatement ps = mock(PreparedStatement.class);

    handler.setParameter(ps, 1, time, null);

    ArgumentCaptor<Timestamp> timestamp = ArgumentCaptor.forClass(Timestamp.class);
    ArgumentCaptor<Calendar> calendar = ArgumentCaptor.forClass(Calendar.class);
    verify(ps).setTimestamp(eq(1), timestamp.capture(), calendar.capture());
    Assertions.assertEquals(time.getMillis(), timestamp.getValue().getTime());
    Assertions.assertEquals("UTC", calendar.getValue().getTimeZone().getID());
  }

  @Test
  public void should_set_null_parameter() throws Exception {
    PreparedStatement ps = mock(PreparedStatement.class);

    handler.setParameter(ps, 2, null, null);

    verify(ps).setTimestamp(eq(2), isNull(), any(Calendar.class));
  }

  @Test
  public void should_read_result_set_by_column_name_and_index() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.getTimestamp(eq("created_at"), any(Calendar.class)))
        .thenReturn(new Timestamp(time.getMillis()));
    when(rs.getTimestamp(eq(3), any(Calendar.class))).thenReturn(null);

    Assertions.assertEquals(time.getMillis(), handler.getResult(rs, "created_at").getMillis());
    Assertions.assertNull(handler.getResult(rs, 3));
  }

  @Test
  public void should_read_result_set_null_by_name_and_value_by_index() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.getTimestamp(eq("updated_at"), any(Calendar.class))).thenReturn(null);
    when(rs.getTimestamp(eq(1), any(Calendar.class))).thenReturn(new Timestamp(time.getMillis()));

    Assertions.assertNull(handler.getResult(rs, "updated_at"));
    Assertions.assertEquals(time.getMillis(), handler.getResult(rs, 1).getMillis());
  }

  @Test
  public void should_read_callable_statement() throws Exception {
    CallableStatement cs = mock(CallableStatement.class);
    when(cs.getTimestamp(eq(1), any(Calendar.class))).thenReturn(new Timestamp(time.getMillis()));
    when(cs.getTimestamp(eq(2), any(Calendar.class))).thenReturn(null);

    Assertions.assertEquals(time.getMillis(), handler.getResult(cs, 1).getMillis());
    Assertions.assertNull(handler.getResult(cs, 2));
  }
}
