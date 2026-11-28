package io.spring.application;

import io.spring.application.CursorPager.Direction;
import io.spring.application.data.CommentData;
import java.util.ArrayList;
import java.util.Arrays;
import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class CursorPagingTest {

  private CommentData commentAt(DateTime time) {
    return new CommentData("id" + time.getMillis(), "body", "article", time, time, null);
  }

  @Test
  public void should_expose_next_flag_and_cursors_for_next_direction() {
    DateTime first = new DateTime(2024, 1, 2, 0, 0, DateTimeZone.UTC);
    DateTime last = new DateTime(2024, 1, 1, 0, 0, DateTimeZone.UTC);
    CursorPager<CommentData> pager =
        new CursorPager<>(Arrays.asList(commentAt(first), commentAt(last)), Direction.NEXT, true);

    Assertions.assertTrue(pager.hasNext());
    Assertions.assertFalse(pager.hasPrevious());
    Assertions.assertEquals(String.valueOf(first.getMillis()), pager.getStartCursor().toString());
    Assertions.assertEquals(String.valueOf(last.getMillis()), pager.getEndCursor().toString());
  }

  @Test
  public void should_expose_previous_flag_for_prev_direction() {
    CursorPager<CommentData> pager =
        new CursorPager<>(
            Arrays.asList(commentAt(new DateTime(2024, 1, 1, 0, 0))), Direction.PREV, true);

    Assertions.assertTrue(pager.hasPrevious());
    Assertions.assertFalse(pager.hasNext());
  }

  @Test
  public void should_return_null_cursors_for_empty_page() {
    CursorPager<CommentData> pager = new CursorPager<>(new ArrayList<>(), Direction.NEXT, false);

    Assertions.assertNull(pager.getStartCursor());
    Assertions.assertNull(pager.getEndCursor());
  }

  @Test
  public void should_round_trip_date_time_cursor() {
    DateTime time = new DateTime(2024, 3, 4, 5, 6, 7, DateTimeZone.UTC);
    DateTimeCursor cursor = new DateTimeCursor(time);

    DateTime parsed = DateTimeCursor.parse(cursor.toString());

    Assertions.assertEquals(time.getMillis(), parsed.getMillis());
    Assertions.assertEquals(DateTimeZone.UTC, parsed.getZone());
    Assertions.assertEquals(time, cursor.getData());
  }

  @Test
  public void should_parse_null_cursor_as_null() {
    Assertions.assertNull(DateTimeCursor.parse(null));
  }

  @Test
  public void should_use_data_to_string_for_generic_page_cursor() {
    PageCursor<String> cursor = new PageCursor<String>("abc") {};

    Assertions.assertEquals("abc", cursor.toString());
    Assertions.assertEquals("abc", cursor.getData());
  }

  @Test
  public void should_clamp_cursor_page_parameter_limit() {
    CursorPageParameter<String> tooLarge = new CursorPageParameter<>("c", 5000, Direction.NEXT);
    Assertions.assertEquals(1000, tooLarge.getLimit());
    Assertions.assertEquals(1001, tooLarge.getQueryLimit());
    Assertions.assertTrue(tooLarge.isNext());
    Assertions.assertEquals("c", tooLarge.getCursor());

    CursorPageParameter<String> negative = new CursorPageParameter<>(null, -1, Direction.PREV);
    Assertions.assertEquals(20, negative.getLimit());
    Assertions.assertFalse(negative.isNext());
  }

  @Test
  public void should_compare_cursor_page_parameters_by_value() {
    CursorPageParameter<String> a = new CursorPageParameter<>("c", 10, Direction.NEXT);
    CursorPageParameter<String> b = new CursorPageParameter<>("c", 10, Direction.NEXT);

    Assertions.assertEquals(a, b);
    Assertions.assertEquals(a.hashCode(), b.hashCode());
    Assertions.assertNotEquals(a, new CursorPageParameter<>("d", 10, Direction.NEXT));
    Assertions.assertNotEquals(a, new CursorPageParameter<>("c", 11, Direction.NEXT));
    Assertions.assertNotEquals(a, new CursorPageParameter<>("c", 10, Direction.PREV));
    Assertions.assertNotEquals(a, new CursorPageParameter<>(null, 10, Direction.NEXT));
    Assertions.assertNotEquals(new CursorPageParameter<>(null, 10, null), a);
    Assertions.assertNotEquals(a, "c");
    Assertions.assertTrue(a.toString().contains("limit=10"));
  }

  @Test
  public void should_clamp_offset_page_values() {
    Page page = new Page(-5, 500);
    Assertions.assertEquals(0, page.getOffset());
    Assertions.assertEquals(100, page.getLimit());

    Page custom = new Page(10, 0);
    Assertions.assertEquals(10, custom.getOffset());
    Assertions.assertEquals(20, custom.getLimit());

    Page small = new Page(3, 5);
    Assertions.assertEquals(5, small.getLimit());
    Assertions.assertEquals(new Page(3, 5), small);
    Assertions.assertEquals(new Page(3, 5).hashCode(), small.hashCode());
    Assertions.assertNotEquals(new Page(4, 5), small);
    Assertions.assertNotEquals(new Page(3, 6), small);
    Assertions.assertNotEquals(small, null);
    Assertions.assertTrue(small.toString().contains("offset=3"));
  }
}
