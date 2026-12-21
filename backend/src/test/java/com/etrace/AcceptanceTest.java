package com.etrace;

import com.etrace.application.*;
import com.etrace.domain.*;
import com.etrace.domain.model.*;
import com.etrace.domain.exception.DomainException;
import com.etrace.infrastructure.entity.PickupOrder;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:dtests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class AcceptanceTest {
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OrderApp orders;
    @Autowired DispatchApp dispatch;
    @Autowired CollectApp collection;
    @Autowired StationApp station;
    @Autowired CertificateApp certificates;
    @Autowired Workflow workflow;
    @Autowired RequestMappingHandlerMapping routes;
    @SpyBean CustodyLedger ledger;
    static final AtomicInteger sequence = new AtomicInteger();
    final OrderApp.CreateOrderCmd cmd = new OrderApp.CreateOrderCmd();
    final OrderApp.CreateOrderCmd.ItemCmd item = new OrderApp.CreateOrderCmd.ItemCmd();
    Long id;

    @BeforeEach void slot() {
        cmd.zoneId = 1L;
        cmd.slotDate = LocalDate.now().plusDays(1);
        cmd.slotCode = "D" + sequence.incrementAndGet();
        cmd.addressText = "测试区";
        cmd.phone = "13812345678";
        item.categoryId = 1L;
        item.quantity = 1;
        cmd.items = List.of(item);
        db.update("insert into time_slot_capacity(zone_id,slot_date,slot_code,start_time,end_time,capacity) values(1,?,?,'09:00','12:00',1)",cmd.slotDate,cmd.slotCode);
    }

    PickupOrder create() {
        PickupOrder order = orders.createOrder(cmd,1L);
        id = order.getId();
        return order;
    }

    void assigned() {
        create();
        dispatch.assign(id,3L,6L);
    }

    void collected() {
        assigned();
        orders.acknowledgeRisk(id,1L,"SELF_WIPE_DECLARED","v1.0");
        orders.confirmHandover(id,1L);
        collection.collect(id.toString(),"3","揽收");
    }

    void receive() {
        collected();
        station.checkIn(id,4L,"入库");
        station.outbound(id,4L,"B"+id,"出站");
        station.confirmRecyclerReceive(id,5L,"接收");
    }

    String issue() {
        receive();
        return certificates.issue(id,1L).getContentHtml();
    }

    List<String> events() {
        return db.queryForList("select event_type from custody_event where order_id=? order by id",String.class,id);
    }

    void state(String expected) {
        assertEquals(expected,db.queryForObject("select status from pickup_order where id=?",String.class,id));
    }

    String token(String username) throws Exception {
        String body = json.writeValueAsString(Map.of("username",username,"password","123456"));
        return json.readTree(mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).required("token").asText();
    }

    void denied(String path, Object body, String user, int http, String code) throws Exception {
        mvc.perform(post("/api/orders"+path).header("satoken",token(user)).contentType("application/json").content(json.writeValueAsBytes(body)))
                .andExpect(status().is(http)).andExpect(jsonPath("$.code").value(code));
    }

    @Test void TC_F_001() throws Exception {
        mvc.perform(post("/api/orders").header("satoken",token("resident1")).contentType("application/json").content(json.writeValueAsBytes(cmd)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("Scheduled"));
    }
    @Test void TC_F_002() throws Exception {
        cmd.zoneId = 99999L;
        denied("",cmd,"resident1",400,"OUT_OF_ZONE");
    }
    @Test void TC_F_002z() throws Exception {
        var body = json.valueToTree(cmd);
        ((com.fasterxml.jackson.databind.node.ObjectNode)body).remove("zoneId");
        denied("",body,"resident1",400,"OUT_OF_ZONE");
    }
    @Test void TC_F_003() throws Exception {
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<String> book = () -> {
                barrier.await(5,TimeUnit.SECONDS);
                try { return orders.createOrder(cmd,1L).getStatus(); }
                catch (DomainException ex) { return ex.getCode().name(); }
            };
            var a = pool.submit(book);
            var b = pool.submit(book);
            assertEquals(Set.of("Scheduled","SLOT_FULL"),new HashSet<>(List.of(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS))));
            assertEquals(1,db.queryForObject("select count(*) from pickup_order where slot_code=?",Integer.class,cmd.slotCode));
            denied("",cmd,"resident1",409,"SLOT_FULL");
        } finally { pool.shutdownNow(); }
    }
    @Test void TC_F_003b() {
        assertFalse(SlotPolicy.overlaps("09:00","12:00","12:00","14:00"));
        assertTrue(SlotPolicy.overlaps("09:00","12:00","11:59","14:00"));
    }
    @Test void TC_F_003c() {
        create();
        orders.cancelOrder(id,1L);
        state("Cancelled");
        assertEquals("Scheduled",create().getStatus());
    }
    @Test void TC_F_004() throws Exception {
        assigned();
        state("Assigned");
        assertEquals(List.of("ORDER_SCHEDULED","ORDER_ASSIGNED"),events());
        mvc.perform(get("/api/orders").header("satoken",token("collector1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id",org.hamcrest.Matchers.hasItem(id.toString())));
    }
    @Test void TC_F_010() throws Exception {
        item.categoryId = 3L;
        assigned();
        denied("/"+id+"/collect",Map.of(),"collector1",409,"NEED_RESIDENT_CONFIRM");
        orders.confirmHandover(id,1L);
        collection.collect(id.toString(),"3","揽收");
        state("Collected");
    }
    @Test void TC_F_020() throws Exception {
        assigned();
        orders.confirmHandover(id,1L);
        var before = events();
        denied("/"+id+"/collect",Map.of(),"collector1",409,"RISK_GATE_BLOCKED");
        state("Assigned");
        assertEquals(before,events());
        assertFalse(events().contains("COLLECTED"));
    }
    @Test void TC_F_021() {
        collected();
        state("Collected");
        assertEquals(List.of("ORDER_SCHEDULED","ORDER_ASSIGNED","RISK_ACKNOWLEDGED","COLLECTED"),events());
    }
    @Test void TC_F_022() {
        collected();
        var ack = db.queryForMap("select * from risk_acknowledgement where order_id=?", id);
        assertEquals(1L, ack.get("acknowledged_by"));
        assertEquals("SELF_WIPE_DECLARED", ack.get("method"));
        assertNotNull(ack.get("acknowledged_at"));
        assertEquals("v1.0",db.queryForObject("select text_version from risk_acknowledgement where order_id=?",String.class,id));
    }
    @Test void TC_F_023() throws Exception {
        db.update("update category set risk_level='HIGH' where id=3");
        try {
            item.categoryId = 3L;
            TC_F_020();
        } finally { db.update("update category set risk_level='LOW' where id=3"); }
    }
    @Test void TC_F_030() {
        issue();
        assertEquals(List.of("ORDER_SCHEDULED","ORDER_ASSIGNED","RISK_ACKNOWLEDGED","COLLECTED","AT_STATION","OUTBOUND","RECEIVED_BY_RECYCLER","CERTIFIED"),events());
        var states = List.of("","Scheduled","Assigned","Assigned","Collected","AtStation","Outbound","ReceivedByRecycler","Certified");
        db.query("select * from custody_event where order_id=? order by id",(rs,i) -> {
            assertEquals(states.get(i),rs.getString("from_status"));
            assertEquals(states.get(i+1),rs.getString("to_status"));
            assertNotNull(rs.getObject("actor_id"));
            assertNotNull(rs.getObject("created_at"));
            return i;
        },id);
        state("Certified");
    }
    @Test void TC_F_031() throws Exception {
        collected();
        var response = mvc.perform(get("/api/orders/"+id).header("satoken",token("resident1"))).andExpect(status().isOk()).andReturn().getResponse();
        var timeline = json.readTree(response.getContentAsByteArray()).required("events");
        var expected = events();
        assertEquals(expected.size(),timeline.size());
        for (int i=0;i<expected.size();i++) assertEquals(expected.get(i),timeline.get(i).required("eventType").asText());
    }
    @Test void TC_F_032() {
        receive();
        state("ReceivedByRecycler");
        assertEquals(List.of("AT_STATION","OUTBOUND","RECEIVED_BY_RECYCLER"),events().subList(4,7));
    }
    @Test void TC_F_035() {
        assertTrue(routes.getHandlerMethods().keySet().stream().flatMap(r -> r.getPatternValues().stream()).noneMatch(p -> p.matches("(?i).*?(event|ledger|custody).*")));
        assertEquals(Set.of("append","listByOrder"),Arrays.stream(CustodyLedger.class.getDeclaredMethods()).map(m -> m.getName()).collect(java.util.stream.Collectors.toSet()));
    }
    @Test void TC_F_040() {
        String html = issue();
        assertTrue(html.contains(orders.findById(id).getOrderNo()));
        assertTrue(html.contains("教学演示凭证，不构成法定环保文书"));
    }
    @Test void TC_F_041() { assertTrue(issue().contains("SELF_WIPE_DECLARED")); }
    @Test void TC_F_050() {
        assigned();
        collection.reject(id.toString(),"3","OTHER","测试");
        state("Rejected");
        assertEquals("OTHER",db.queryForObject("select reject_reason_code from pickup_order where id=?",String.class,id));
    }
    @Test void TC_F_060() {
        create();
        db.update("update time_slot_capacity set capacity=2 where slot_code=?",cmd.slotCode);
        create();
        assertEquals("SLOT_FULL",assertThrows(DomainException.class,this::create).getCode().name());
    }
    @Test void TC_F_080() {
        var order = create();
        assertEquals("ILLEGAL_TRANSITION",assertThrows(DomainException.class,()->workflow.transition(order,OrderStatus.Collected,new Actor("3",Role.COLLECTOR),TransitionContext.empty())).getCode().name());
        assertEquals("Scheduled",order.getStatus());
        assertEquals(List.of("ORDER_SCHEDULED"),events());
    }
    @Test void TC_F_081() throws Exception {
        assigned();
        orders.suspend(id,6L,"挂起");
        String path = "/"+id+"/exception/resolve";
        denied(path,Map.of("action","RESUME"),"resident1",403,"FORBIDDEN");
        state("Exception");
        orders.resolveException(id,6L,"RESUME","恢复",null);
        state("Assigned");
        assertTrue(events().contains("EXCEPTION_RESOLVED"));
        orders.suspend(id,6L,"挂起");
        orders.resolveException(id,6L,"CANCEL","终止",null);
        state("Cancelled");
        assertTrue(events().contains("CANCELLED"));
        create();
    }
    @Test void TC_N_003() {
        item.categoryId = 3L;
        assigned();
        orders.confirmHandover(id,1L);
        var before = events();
        var fault = new IllegalStateException("ledger failure");
        doThrow(fault).when(ledger).append(eq(id),eq("COLLECTED"),any(),any(),any(),any(),any());
        assertSame(fault,assertThrows(IllegalStateException.class,()->collection.collect(id.toString(),"3","揽收")));
        state("Assigned");
        assertEquals(before,events());
        doCallRealMethod().when(ledger).append(eq(id),eq("COLLECTED"),any(),any(),any(),any(),any());
        collection.collect(id.toString(),"3","揽收");
        state("Collected");
    }
    @Test void TC_N_004() throws Exception {
        create();
        denied("/"+id+"/assign",Map.of("collectorId",3),"resident1",403,"FORBIDDEN");
        state("Scheduled");
    }
    @Test void TC_N_005() throws Exception {
        String html = issue();
        assertTrue(html.contains("138****5678"));
        assertFalse(html.contains(cmd.phone));
        for (String path : List.of("/api/orders", "/api/orders/" + id)) {
            var text = mvc.perform(get(path).header("satoken", token("resident1")))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertTrue(text.contains("138****5678"));
            assertFalse(text.contains(cmd.phone));
        }
    }

    @Test void TC_F_081a() {
        assigned();
        Long original = id;
        orders.confirmHandover(id, 1L);
        orders.suspend(original, 6L, "临时挂起");
        Long replacement = create().getId();
        id = original;
        var before = events();
        var failure = assertThrows(DomainException.class,
                () -> orders.resolveException(original, 6L, "RESUME", "恢复", null));
        assertEquals("SLOT_FULL", failure.getCode().name());
        state("Exception");
        assertEquals(before, events());
        orders.cancelOrder(replacement, 1L);
        orders.resolveException(original, 6L, "RESUME", "恢复", null);
        state("Assigned");
        assertNull(orders.findById(original).getResidentConfirmedAt());
        assertEquals("SLOT_FULL", assertThrows(DomainException.class, this::create).getCode().name());
    }

    @Test void TC_F_081b() throws Exception {
        item.categoryId = 3L;
        create();
        orders.suspend(id, 6L, "未派单挂起");
        String path = "/api/orders/" + id + "/exception/resolve";
        denied("/" + id + "/exception/resolve", Map.of("action","RESUME"), "admin1",409,"ILLEGAL_TRANSITION");
        mvc.perform(post(path).header("satoken", token("admin1")).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("action", "RESUME", "collectorId", 3))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignment.collectorId").value("3"));
        orders.confirmHandover(id, 1L);
        collection.collect(id.toString(), "3", "恢复后履约");
        state("Collected");
    }

    @Test void TC_N_004a() throws Exception {
        collected();
        String path = "/" + id;
        var before = events();
        denied(path + "/station/check-in", Map.of(), "resident1", 403, "FORBIDDEN");
        assertEquals(before, events());
        state("Collected");
        station.checkIn(id, 4L, "入库");
        denied(path + "/station/outbound", Map.of("batchNo","B1"), "collector1", 403, "FORBIDDEN");
        state("AtStation");
        station.outbound(id, 4L, "B1", "出站");
        denied(path + "/recycler/receive", Map.of(), "station1", 403, "FORBIDDEN");
        state("Outbound");
        station.confirmRecyclerReceive(id, 5L, "接收");
        denied(path + "/certificate", Map.of(), "recycler1", 403, "FORBIDDEN");
        mvc.perform(get("/api/orders" + path).header("satoken", token("resident2")))
                .andExpect(status().isForbidden());
        state("ReceivedByRecycler");
    }

    @Test void TC_F_060a() throws Exception {
        String admin = token("admin1");
        Long slotId = db.queryForObject("select id from time_slot_capacity where slot_code=?", Long.class, cmd.slotCode);
        String url = "/api/admin/slots/" + slotId;
        mvc.perform(patch(url).header("satoken",token("resident1")).contentType("application/json")
                .content("{\"capacity\":2}")).andExpect(status().isForbidden());
        mvc.perform(patch(url).header("satoken", admin).contentType("application/json")
                .content("{\"capacity\":2}")).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(2));
        try {
            mvc.perform(patch("/api/admin/zones/1").header("satoken", admin).contentType("application/json")
                    .content("{\"enabled\":false}")).andExpect(status().isOk());
            denied("", cmd, "resident1", 400, "OUT_OF_ZONE");
            mvc.perform(patch("/api/admin/zones/1").header("satoken", admin).contentType("application/json")
                    .content("{\"enabled\":true}")).andExpect(status().isOk());
            mvc.perform(patch("/api/admin/categories/3").header("satoken", admin).contentType("application/json")
                    .content("{\"riskLevel\":\"HIGH\",\"enabled\":true}")).andExpect(status().isOk());
            item.categoryId = 3L;
            assigned();
            orders.confirmHandover(id, 1L);
            denied("/" + id + "/collect", Map.of(), "collector1",409,"RISK_GATE_BLOCKED");
            mvc.perform(patch(url).header("satoken",admin).contentType("application/json")
                    .content("{\"capacity\":0}")).andExpect(status().isConflict());
        } finally {
            db.update("update service_zone set enabled=true where id=1");
            db.update("update category set risk_level='LOW' where id=3");
        }
    }

    @Test void TC_N_008() throws Exception {
        mvc.perform(get("/api/meta/init")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/meta/init").header("Authorization","Bearer " + token("resident1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slots[0].occupied").isNumber())
                .andExpect(jsonPath("$.slots[0].remaining").isNumber());
        create();
        String path = "/" + id;
        denied(path + "/assign", Map.of("collectorId", 2), "admin1",403,"FORBIDDEN");
        denied(path + "/confirm-handover", Map.of(), "resident1",409,"ILLEGAL_TRANSITION");
        denied(path + "/risk-ack", Map.of("method","UNKNOWN","textVersion","v1.0"), "resident1",409,"ILLEGAL_TRANSITION");
        denied(path + "/risk-ack", Map.of("method","SELF_WIPE_DECLARED","textVersion","other"), "resident1",409,"ILLEGAL_TRANSITION");
        state("Scheduled");
        assertEquals(List.of("ORDER_SCHEDULED"), events());
        assertNull(orders.findById(id).getResidentConfirmedAt());
    }
}
