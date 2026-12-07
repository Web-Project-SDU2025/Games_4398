package cn.edu.sdu.java.server.services;

import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.util.AdminQueryRules;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 从现有游戏记录和流水汇总运营数据，查询过程不修改业务表 */
@Service
public class OperationsService {
    /** 默认展示最近七天，最多允许查询九十天 */
    private static final int DEFAULT_DAYS = 7;
    private static final int MAX_DAYS = 90;
    /** 热度榜最多展示十款游戏 */
    private static final int RANK_LIMIT = 10;
    private final JdbcTemplate database;

    /** 使用应用已有数据源读取游戏记录和账本 */
    public OperationsService(JdbcTemplate database) {
        this.database = database;
    }

    /** 校验日期后返回区间统计、排行和逐日游玩数据 */
    @Transactional(readOnly = true)
    public Map<String, Object> report(DataRequest request) {
        LocalDate today = LocalDate.now(AdminQueryRules.DATE_ZONE);
        LocalDate end = readDate(request.getString("endDate"), today);
        LocalDate start = readDate(request.getString("startDate"), end.minusDays(DEFAULT_DAYS - 1));
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days < 1 || days > MAX_DAYS || end.isAfter(today) || start.getYear() < 1000) {
            throw new IllegalArgumentException("请选择连续 1 至 " + MAX_DAYS + " 天，结束日不能晚于今天");
        }
        LocalDate nextDay = end.plusDays(1);
        Timestamp ledgerStart = Timestamp.from(start.atStartOfDay(AdminQueryRules.DATE_ZONE).toInstant());
        Timestamp ledgerEnd = Timestamp.from(nextDay.atStartOfDay(AdminQueryRules.DATE_ZONE).toInstant());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("startDate", start.toString());
        result.put("endDate", end.toString());
        result.put("ledger", database.queryForMap("""
            select count(case when entry_id like 'purchase:%' and amount < 0 then 1 end) as orders,
                   coalesce(sum(case when amount > 0 then amount else 0 end), 0) as income,
                   coalesce(sum(case when amount < 0 then -amount else 0 end), 0) as expense
            from blockcoin_entry where created_at >= ? and created_at < ?
            """, ledgerStart, ledgerEnd));
        result.put("activity", database.queryForMap("""
            select count(*) as plays, count(distinct user_id) as players,
                   coalesce(sum(duration_seconds), 0) as duration
            from game_record where played_at >= ? and played_at < ?
            """, start.atStartOfDay(), nextDay.atStartOfDay()));
        result.put("ranking", database.queryForList("""
            select game.name as name, count(*) as plays
            from game_record play join game on play.game_id = game.game_id
            where play.played_at >= ? and play.played_at < ?
            group by game.game_id, game.name order by plays desc, game.game_id limit ?
            """, start.atStartOfDay(), nextDay.atStartOfDay(), RANK_LIMIT));
        result.put("daily", dailyRows(start, nextDay));
        return result;
    }

    /** 转换表单日期，空值使用调用方给出的默认日期 */
    private LocalDate readDate(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        if (value.length() != 10) {
            throw new IllegalArgumentException("日期格式应为年-月-日");
        }
        return LocalDate.parse(value);
    }

    /** 给没有游玩记录的日期补零，图表仍按连续日期显示 */
    private List<Map<String, Object>> dailyRows(LocalDate start, LocalDate nextDay) {
        List<Map<String, Object>> rows = database.queryForList("""
            select date(played_at) as day, count(*) as plays, count(distinct user_id) as players
            from game_record where played_at >= ? and played_at < ? group by date(played_at)
            """, start.atStartOfDay(), nextDay.atStartOfDay());
        Map<String, Map<String, Object>> byDay = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            byDay.put(row.get("day").toString(), row);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (LocalDate day = start; day.isBefore(nextDay); day = day.plusDays(1)) {
            String date = day.toString();
            Map<String, Object> row = byDay.get(date);
            if (row == null) {
                row = Map.of("plays", 0, "players", 0);
            }
            result.add(Map.of("day", date, "plays", row.get("plays"), "players", row.get("players")));
        }
        return result;
    }
}
