INSERT INTO sys_user (username, password_hash, role, display_name, phone) VALUES
('resident1', '123456', 'RESIDENT', '居民一', '13812345678'),
('resident2', '123456', 'RESIDENT', '居民二', '13987654321'),
('collector1', '123456', 'COLLECTOR', '回收员一', '13711112222'),
('station1', '123456', 'STATION', '仓管一', '13633334444'),
('recycler1', '123456', 'RECYCLER', '处置方一', '13555556666'),
('admin1', '123456', 'ADMIN', '管理员一', '13477778888');

INSERT INTO service_zone (code, name, enabled) VALUES
('ZONE_A', '泉城示范区A', TRUE),
('ZONE_B', '泉城示范区B', TRUE);

INSERT INTO category (code, name, risk_level, enabled) VALUES
('PHONE', '智能手机', 'HIGH', TRUE),
('LAPTOP', '笔记本电脑', 'HIGH', TRUE),
('SMALL_APPLIANCE', '小家电', 'LOW', TRUE),
('HAZARDOUS', '工业危废', 'FORBIDDEN', TRUE);

INSERT INTO time_slot_capacity (zone_id, slot_date, slot_code, start_time, end_time, capacity) VALUES
(1, DATEADD('DAY', 1, CURRENT_DATE), '09:00-12:00', '09:00', '12:00', 2),
(1, DATEADD('DAY', 1, CURRENT_DATE), '14:00-18:00', '14:00', '18:00', 5),
(1, DATEADD('DAY', 2, CURRENT_DATE), '09:00-12:00', '09:00', '12:00', 5),
(2, DATEADD('DAY', 1, CURRENT_DATE), '09:00-12:00', '09:00', '12:00', 2),
(2, DATEADD('DAY', 1, CURRENT_DATE), '14:00-18:00', '14:00', '18:00', 5),
(2, DATEADD('DAY', 2, CURRENT_DATE), '09:00-12:00', '09:00', '12:00', 5);