-- Mỗi 2 giây: mọi phiên của ứng dụng đang giữ transaction / đang chạy câu lệnh, kèm pid đang chặn nó
\pset fieldsep '\t'
SELECT round(extract(epoch FROM clock_timestamp())::numeric, 1), pid, state, coalesce(wait_event_type, '-'), coalesce(wait_event, '-'),
       coalesce(round(1000 * extract(epoch FROM clock_timestamp() - xact_start)), 0), round(1000 * extract(epoch FROM clock_timestamp() - state_change)),
       coalesce(array_to_string(pg_blocking_pids(pid), ','), ''), left(regexp_replace(query, '\s+', ' ', 'g'), 200)
FROM pg_stat_activity
WHERE backend_type = 'client backend' AND datname = 'petcare' AND state <> 'idle' AND pid <> pg_backend_pid()
\watch 2
