INSERT INTO bank (name, address, lng, lat, phone, open_time, service_type, source, source_poi_id, last_seen_at, create_time, update_time)
SELECT '招商银行深圳分行营业部', '深圳市福田区深南大道7088号', 114.057868, 22.543099, '0755-88000000', '09:00-17:00', '综合银行', '演示数据', 'demo-bank-1', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM bank WHERE source='演示数据' AND source_poi_id='demo-bank-1');

INSERT INTO bank (name, address, lng, lat, phone, open_time, service_type, source, source_poi_id, last_seen_at, create_time, update_time)
SELECT '中国工商银行市民中心支行', '深圳市福田区福中三路市民中心', 114.063553, 22.548019, '0755-95588', '09:00-17:30', '综合银行', '演示数据', 'demo-bank-2', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM bank WHERE source='演示数据' AND source_poi_id='demo-bank-2');

INSERT INTO bank (name, address, lng, lat, phone, open_time, service_type, source, source_poi_id, last_seen_at, create_time, update_time)
SELECT '中国建设银行会展中心ATM', '深圳市福田区福华三路会展中心', 114.055306, 22.535805, '95533', '24小时', 'ATM', '演示数据', 'demo-bank-3', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM bank WHERE source='演示数据' AND source_poi_id='demo-bank-3');

INSERT INTO community (name, address, lng, lat, build_year, avg_price, source, source_poi_id, last_seen_at, create_time, update_time)
SELECT '岗厦北示范小区', '深圳市福田区岗厦北', 114.061200, 22.540900, 2012, 108000, '演示数据', 'demo-community-1', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM community WHERE source='演示数据' AND source_poi_id='demo-community-1');

INSERT INTO community (name, address, lng, lat, build_year, avg_price, source, source_poi_id, last_seen_at, create_time, update_time)
SELECT '中心区花园', '深圳市福田区中心四路', 114.071300, 22.540100, 2008, 98000, '演示数据', 'demo-community-2', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM community WHERE source='演示数据' AND source_poi_id='demo-community-2');

