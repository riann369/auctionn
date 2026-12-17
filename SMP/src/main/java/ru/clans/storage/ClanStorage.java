package ru.clans.storage;

import ru.riann369.smp.UnifiedSMPPlugin;
import java.io.File;
import java.sql.*;
import java.util.*;

public final class ClanStorage implements AutoCloseable {
    private final Connection connection;

    public record Clan(long id, String name, UUID owner, String description, double bank) {}
    public record Member(UUID uuid, String rank, long joinedAt) {}

    public ClanStorage(UnifiedSMPPlugin plugin) throws SQLException {
        File clansFolder = new File(plugin.getDataFolder().getParentFile(), "Clans");
        File database = new File(clansFolder, "clans.db");
        if (!clansFolder.exists() && !clansFolder.mkdirs())
            throw new SQLException("Не удалось создать папку плагина");
        connection = DriverManager.getConnection("jdbc:sqlite:" + database.getAbsolutePath());
    }

    public synchronized void initialize() throws SQLException {
        try (Statement s = connection.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("""
                CREATE TABLE IF NOT EXISTS clans(
                  id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                  owner_uuid TEXT NOT NULL, description TEXT NOT NULL DEFAULT '',
                  bank REAL NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS members(
                  player_uuid TEXT PRIMARY KEY, clan_id INTEGER NOT NULL, rank TEXT NOT NULL,
                  joined_at INTEGER NOT NULL, FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS bank_transactions(
                  id INTEGER PRIMARY KEY AUTOINCREMENT, clan_id INTEGER NOT NULL,
                  amount REAL NOT NULL, created_at INTEGER NOT NULL,
                  FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS applications(
                  clan_id INTEGER NOT NULL, player_uuid TEXT NOT NULL, created_at INTEGER NOT NULL,
                  PRIMARY KEY(clan_id,player_uuid), FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS invites(
                  clan_id INTEGER NOT NULL, target_uuid TEXT NOT NULL, inviter_uuid TEXT NOT NULL,
                  created_at INTEGER NOT NULL, PRIMARY KEY(clan_id,target_uuid),
                  FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS wars(
                  id INTEGER PRIMARY KEY AUTOINCREMENT, clan_a INTEGER NOT NULL, clan_b INTEGER NOT NULL,
                  status TEXT NOT NULL, started_at INTEGER NOT NULL,
                  FOREIGN KEY(clan_a) REFERENCES clans(id) ON DELETE CASCADE,
                  FOREIGN KEY(clan_b) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS territories(
                  clan_id INTEGER PRIMARY KEY, world TEXT NOT NULL,
                  x1 INTEGER NOT NULL,y1 INTEGER NOT NULL,z1 INTEGER NOT NULL,
                  x2 INTEGER NOT NULL,y2 INTEGER NOT NULL,z2 INTEGER NOT NULL,
                  expansions INTEGER NOT NULL DEFAULT 0,
                  FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS alliance_requests(
                  from_clan INTEGER NOT NULL, to_clan INTEGER NOT NULL, created_at INTEGER NOT NULL,
                  PRIMARY KEY(from_clan,to_clan),
                  FOREIGN KEY(from_clan) REFERENCES clans(id) ON DELETE CASCADE,
                  FOREIGN KEY(to_clan) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS alliances(
                  clan_a INTEGER NOT NULL, clan_b INTEGER NOT NULL, created_at INTEGER NOT NULL,
                  PRIMARY KEY(clan_a,clan_b),
                  FOREIGN KEY(clan_a) REFERENCES clans(id) ON DELETE CASCADE,
                  FOREIGN KEY(clan_b) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS telegram_links(
                  player_uuid TEXT PRIMARY KEY, chat_id TEXT NOT NULL UNIQUE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS telegram_codes(
                  player_uuid TEXT PRIMARY KEY, code TEXT NOT NULL UNIQUE, expires_at INTEGER NOT NULL)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS player_stats(
                  player_uuid TEXT PRIMARY KEY, kills INTEGER NOT NULL DEFAULT 0,
                  deaths INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL DEFAULT 0)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS clan_progress(
                  clan_id INTEGER PRIMARY KEY, level INTEGER NOT NULL DEFAULT 1, xp INTEGER NOT NULL DEFAULT 0,
                  pvp_enabled INTEGER NOT NULL DEFAULT 0, home_world TEXT, home_x REAL, home_y REAL, home_z REAL,
                  home_yaw REAL, home_pitch REAL,
                  FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS clan_tags(
                  clan_id INTEGER PRIMARY KEY, tag TEXT NOT NULL UNIQUE COLLATE NOCASE,
                  gradient_start TEXT NOT NULL DEFAULT '#00E5FF', gradient_end TEXT NOT NULL DEFAULT '#9B5CFF',
                  FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS clan_store(
                  clan_id INTEGER NOT NULL, slot INTEGER NOT NULL, item BLOB NOT NULL,
                  PRIMARY KEY(clan_id,slot), FOREIGN KEY(clan_id) REFERENCES clans(id) ON DELETE CASCADE)
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS pvp_cooldowns(
                  killer_uuid TEXT NOT NULL,victim_uuid TEXT NOT NULL,killed_at INTEGER NOT NULL,
                  PRIMARY KEY(killer_uuid,victim_uuid))
                """);
        }
        // Миграции для ранней версии базы.
        addColumnIfMissing("description", "ALTER TABLE clans ADD COLUMN description TEXT NOT NULL DEFAULT ''");
        addColumnIfMissing("bank", "ALTER TABLE clans ADD COLUMN bank REAL NOT NULL DEFAULT 0");
    }

    private void addColumnIfMissing(String column, String sql) throws SQLException {
        boolean found=false;
        try (Statement s=connection.createStatement(); ResultSet r=s.executeQuery("PRAGMA table_info(clans)")) {
            while(r.next()) if(column.equalsIgnoreCase(r.getString("name"))) found=true;
        }
        if(!found) try(Statement s=connection.createStatement()){s.execute(sql);}
    }

    public synchronized Optional<Clan> clanByPlayer(UUID player) throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("""
            SELECT c.id,c.name,c.owner_uuid,c.description,c.bank FROM clans c
            JOIN members m ON m.clan_id=c.id WHERE m.player_uuid=?""")){
            p.setString(1,player.toString()); try(ResultSet r=p.executeQuery()){
                return r.next()?Optional.of(readClan(r)):Optional.empty();
            }
        }
    }
    public synchronized Optional<Clan> clanByName(String name) throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("SELECT id,name,owner_uuid,description,bank FROM clans WHERE name=? COLLATE NOCASE")){
            p.setString(1,name);try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(readClan(r)):Optional.empty();}
        }
    }
    public synchronized Optional<Clan> clanById(long id) throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("SELECT id,name,owner_uuid,description,bank FROM clans WHERE id=?")){
            p.setLong(1,id);try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(readClan(r)):Optional.empty();}
        }
    }
    private Clan readClan(ResultSet r)throws SQLException{return new Clan(r.getLong(1),r.getString(2),UUID.fromString(r.getString(3)),r.getString(4),r.getDouble(5));}
    public synchronized boolean clanNameExists(String name)throws SQLException{return clanByName(name).isPresent();}
    public synchronized List<String> listClanNames()throws SQLException{
        List<String> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT name FROM clans ORDER BY name");ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1));}return out;
    }
    public synchronized List<Member> members(long clanId)throws SQLException{
        List<Member> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_uuid,rank,joined_at FROM members WHERE clan_id=? ORDER BY joined_at")){
            p.setLong(1,clanId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Member(UUID.fromString(r.getString(1)),r.getString(2),r.getLong(3)));}
        }return out;
    }
    public synchronized String rank(UUID player)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT rank FROM members WHERE player_uuid=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?r.getString(1):null;}}
    }
    public synchronized boolean createClan(String name,UUID owner)throws SQLException{
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO clans(name,owner_uuid,created_at) VALUES(?,?,?)",Statement.RETURN_GENERATED_KEYS)){
                p.setString(1,name);p.setString(2,owner.toString());p.setLong(3,System.currentTimeMillis());p.executeUpdate();
                try(ResultSet k=p.getGeneratedKeys()){if(!k.next())throw new SQLException("Не удалось получить ID клана");long id=k.getLong(1);
                    try(PreparedStatement m=connection.prepareStatement("INSERT INTO members(player_uuid,clan_id,rank,joined_at) VALUES(?,?,?,?)")){
                        m.setString(1,owner.toString());m.setLong(2,id);m.setString(3,"FOUNDER");m.setLong(4,System.currentTimeMillis());m.executeUpdate();
                    }
                }
            }connection.commit();return true;
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }
    public record Application(UUID player,long createdAt){}
    public synchronized boolean applyToClan(long clan,UUID player)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO applications(clan_id,player_uuid,created_at) VALUES(?,?,?)")){
            p.setLong(1,clan);p.setString(2,player.toString());p.setLong(3,System.currentTimeMillis());return p.executeUpdate()>0;
        }
    }
    public synchronized List<Application> applications(long clan)throws SQLException{
        List<Application> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_uuid,created_at FROM applications WHERE clan_id=? AND created_at>=? ORDER BY created_at")){
            p.setLong(1,clan);p.setLong(2,System.currentTimeMillis()-604800000L);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Application(UUID.fromString(r.getString(1)),r.getLong(2)));}
        }return out;
    }
    public synchronized boolean acceptApplication(long clan,UUID player,int max)throws SQLException{
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM applications WHERE clan_id=? AND player_uuid=? AND created_at>=?")){
                p.setLong(1,clan);p.setString(2,player.toString());p.setLong(3,System.currentTimeMillis()-604800000L);try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}}
            }
            if(clanByPlayer(player).isPresent()||members(clan).size()>=max){connection.rollback();return false;}
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO members(player_uuid,clan_id,rank,joined_at) VALUES(?,?,?,?)")){
                p.setString(1,player.toString());p.setLong(2,clan);p.setString(3,"MEMBER");p.setLong(4,System.currentTimeMillis());p.executeUpdate();
            }
            try(PreparedStatement p=connection.prepareStatement("DELETE FROM applications WHERE player_uuid=?")){
                p.setString(1,player.toString());p.executeUpdate();
            }
            try(PreparedStatement p=connection.prepareStatement("DELETE FROM invites WHERE target_uuid=?")){
                p.setString(1,player.toString());p.executeUpdate();
            }
            connection.commit();return true;
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }
    public synchronized boolean rejectApplication(long clan,UUID player)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM applications WHERE clan_id=? AND player_uuid=?")){
            p.setLong(1,clan);p.setString(2,player.toString());return p.executeUpdate()>0;
        }
    }
    public synchronized boolean invite(long clan,UUID target,UUID inviter)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO invites VALUES(?,?,?,?)")){
            p.setLong(1,clan);p.setString(2,target.toString());p.setString(3,inviter.toString());p.setLong(4,System.currentTimeMillis());return p.executeUpdate()>0;
        }
    }
    public synchronized Optional<Long> inviteClan(UUID target)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT clan_id FROM invites WHERE target_uuid=? AND created_at>=? ORDER BY created_at DESC LIMIT 1")){
            p.setString(1,target.toString());p.setLong(2,System.currentTimeMillis()-604800000L);try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(r.getLong(1)):Optional.empty();}
        }
    }
    public synchronized void denyInvite(UUID target)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM invites WHERE target_uuid=?")){p.setString(1,target.toString());p.executeUpdate();}
    }
    public synchronized boolean acceptInvite(UUID target,long clanId,int max)throws SQLException{
        if(clanByPlayer(target).isPresent()||members(clanId).size()>=max)return false;
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO members VALUES(?,?,?,?)")){
            p.setString(1,target.toString());p.setLong(2,clanId);p.setString(3,"MEMBER");p.setLong(4,System.currentTimeMillis());
            if(p.executeUpdate()==0)return false;
        }
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM invites WHERE target_uuid=?")){p.setString(1,target.toString());p.executeUpdate();}
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM applications WHERE player_uuid=?")){p.setString(1,target.toString());p.executeUpdate();}
        return true;
    }
    public synchronized void removeMember(UUID player)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM members WHERE player_uuid=?")){p.setString(1,player.toString());p.executeUpdate();}
    }
    public synchronized void disband(long id)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM clans WHERE id=?")){p.setLong(1,id);p.executeUpdate();}
    }
    public synchronized boolean setRank(UUID player,String rank)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE members SET rank=? WHERE player_uuid=?")){p.setString(1,rank);p.setString(2,player.toString());return p.executeUpdate()>0;}
    }
    public synchronized void setDescription(long id,String description)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET description=? WHERE id=?")){p.setString(1,description);p.setLong(2,id);p.executeUpdate();}
    }
    public synchronized boolean changeBank(long id,double amount)throws SQLException{
        if(!Double.isFinite(amount)||amount==0)return false;
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET bank=bank+? WHERE id=? AND bank+?>=-0.00001")){
                p.setDouble(1,amount);p.setLong(2,id);p.setDouble(3,amount);if(p.executeUpdate()==0){connection.rollback();return false;}
            }
            try(PreparedStatement p=connection.prepareStatement("INSERT INTO bank_transactions(clan_id,amount,created_at) VALUES(?,?,?)")){
                p.setLong(1,id);p.setDouble(2,amount);p.setLong(3,System.currentTimeMillis());p.executeUpdate();
            }
            connection.commit();return true;
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }
    public record BankEntry(double amount,long createdAt){}
    public synchronized List<BankEntry> bankLog(long clan,int limit)throws SQLException{
        List<BankEntry> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT amount,created_at FROM bank_transactions WHERE clan_id=? ORDER BY id DESC LIMIT ?")){
            p.setLong(1,clan);p.setInt(2,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new BankEntry(r.getDouble(1),r.getLong(2)));}
        }return out;
    }
    public synchronized List<Clan> topBankClans(int limit)throws SQLException{
        List<Clan> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT id,name,owner_uuid,description,bank FROM clans ORDER BY bank DESC LIMIT ?")){
            p.setInt(1,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(readClan(r));}
        }return out;
    }
    public synchronized boolean declareWar(long a,long b)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM wars WHERE status IN ('ACTIVE','PENDING') AND ((clan_a=? AND clan_b=?) OR (clan_a=? AND clan_b=?))")){
            p.setLong(1,a);p.setLong(2,b);p.setLong(3,b);p.setLong(4,a);try(ResultSet r=p.executeQuery()){if(r.next())return false;}
        }
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO wars(clan_a,clan_b,status,started_at) VALUES(?,?,'PENDING',?)")){
            p.setLong(1,a);p.setLong(2,b);p.setLong(3,System.currentTimeMillis());p.executeUpdate();return true;
        }
    }

    public synchronized boolean acceptWar(long a,long b)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE wars SET status='ACTIVE',started_at=? WHERE status='PENDING' AND clan_a=? AND clan_b=?")){
            p.setLong(1,System.currentTimeMillis());p.setLong(2,b);p.setLong(3,a);return p.executeUpdate()>0;
        }
    }
    public synchronized boolean denyWar(long a,long b)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE wars SET status='DENIED' WHERE status='PENDING' AND clan_a=? AND clan_b=?")){
            p.setLong(1,b);p.setLong(2,a);return p.executeUpdate()>0;
        }
    }
    public synchronized void renameClan(long id,String name)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET name=? WHERE id=?")){p.setString(1,name);p.setLong(2,id);p.executeUpdate();}
    }
    public synchronized void transferLeader(long clan,UUID next,UUID current)throws SQLException{
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            try(PreparedStatement p=connection.prepareStatement("UPDATE members SET rank='DEPUTY' WHERE player_uuid=? AND clan_id=?")){p.setString(1,current.toString());p.setLong(2,clan);p.executeUpdate();}
            try(PreparedStatement p=connection.prepareStatement("UPDATE members SET rank='FOUNDER' WHERE player_uuid=? AND clan_id=?")){p.setString(1,next.toString());p.setLong(2,clan);if(p.executeUpdate()==0)throw new SQLException("Новый лидер не состоит в клане");}
            try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET owner_uuid=? WHERE id=?")){p.setString(1,next.toString());p.setLong(2,clan);p.executeUpdate();}
            connection.commit();
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }
    public synchronized boolean expandTerritory(long clan,int amount,int maxExpansions,double cost)throws SQLException{
        if(amount<=0||maxExpansions<0||!Double.isFinite(cost)||cost<0)return false;
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            int x1,z1,x2,z2,expansions;String world;
            try(PreparedStatement p=connection.prepareStatement("SELECT world,x1,z1,x2,z2,expansions FROM territories WHERE clan_id=?")){
                p.setLong(1,clan);try(ResultSet r=p.executeQuery()){if(!r.next()){connection.rollback();return false;}world=r.getString(1);x1=r.getInt(2);z1=r.getInt(3);x2=r.getInt(4);z2=r.getInt(5);expansions=r.getInt(6);}
            }
            if(expansions>=maxExpansions){connection.rollback();return false;}
            int nx1=Math.min(x1,x2)-amount,nz1=Math.min(z1,z2)-amount;
            int nx2=Math.max(x1,x2)+amount,nz2=Math.max(z1,z2)+amount;
            for(Territory t:territories()){
                if(t.clanId()==clan||!t.world().equals(world))continue;
                if(nx1<=Math.max(t.x1(),t.x2())&&nx2>=Math.min(t.x1(),t.x2())
                    &&nz1<=Math.max(t.z1(),t.z2())&&nz2>=Math.min(t.z1(),t.z2())){
                    connection.rollback();return false;
                }
            }
            try(PreparedStatement p=connection.prepareStatement("UPDATE clans SET bank=bank-? WHERE id=? AND bank>=?")){
                p.setDouble(1,cost);p.setLong(2,clan);p.setDouble(3,cost);if(p.executeUpdate()==0){connection.rollback();return false;}
            }
            try(PreparedStatement p=connection.prepareStatement("UPDATE territories SET x1=?,z1=?,x2=?,z2=?,expansions=expansions+1 WHERE clan_id=?")){
                p.setInt(1,nx1);p.setInt(2,nz1);p.setInt(3,nx2);p.setInt(4,nz2);p.setLong(5,clan);p.executeUpdate();
            }
            if(cost>0)try(PreparedStatement p=connection.prepareStatement("INSERT INTO bank_transactions(clan_id,amount,created_at) VALUES(?,?,?)")){
                p.setLong(1,clan);p.setDouble(2,-cost);p.setLong(3,System.currentTimeMillis());p.executeUpdate();
            }
            connection.commit();return true;
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }

    public synchronized boolean atWar(long a,long b)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM wars WHERE status='ACTIVE' AND ((clan_a=? AND clan_b=?) OR (clan_a=? AND clan_b=?))")){
            p.setLong(1,a);p.setLong(2,b);p.setLong(3,b);p.setLong(4,a);try(ResultSet r=p.executeQuery()){return r.next();}
        }
    }
    public synchronized void endWars(long clan)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE wars SET status='ENDED' WHERE status IN ('ACTIVE','PENDING') AND (clan_a=? OR clan_b=?)")){p.setLong(1,clan);p.setLong(2,clan);p.executeUpdate();}
    }
    public synchronized boolean recordKill(UUID killer,UUID victim,long cooldownMs)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT killed_at FROM pvp_cooldowns WHERE killer_uuid=? AND victim_uuid=?")){
            p.setString(1,killer.toString());p.setString(2,victim.toString());try(ResultSet r=p.executeQuery()){if(r.next()&&System.currentTimeMillis()-r.getLong(1)<cooldownMs)return false;}
        }
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO pvp_cooldowns VALUES(?,?,?)")){
            p.setString(1,killer.toString());p.setString(2,victim.toString());p.setLong(3,System.currentTimeMillis());p.executeUpdate();
        }return true;
    }


    public record PlayerStats(int kills,int deaths) {}
    public synchronized void recordDeathStat(UUID victim)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO player_stats(player_uuid,kills,deaths,updated_at) VALUES(?,0,1,?) ON CONFLICT(player_uuid) DO UPDATE SET deaths=deaths+1,updated_at=excluded.updated_at")){
            p.setString(1,victim.toString());p.setLong(2,System.currentTimeMillis());p.executeUpdate();
        }
    }
    public synchronized void recordPvpStats(UUID killer,UUID victim)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO player_stats(player_uuid,kills,deaths,updated_at) VALUES(?,1,0,?) ON CONFLICT(player_uuid) DO UPDATE SET kills=kills+1,updated_at=excluded.updated_at")){p.setString(1,killer.toString());p.setLong(2,System.currentTimeMillis());p.executeUpdate();}
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO player_stats(player_uuid,kills,deaths,updated_at) VALUES(?,0,1,?) ON CONFLICT(player_uuid) DO UPDATE SET deaths=deaths+1,updated_at=excluded.updated_at")){p.setString(1,victim.toString());p.setLong(2,System.currentTimeMillis());p.executeUpdate();}
    }
    public synchronized PlayerStats playerStats(UUID player)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT kills,deaths FROM player_stats WHERE player_uuid=?")){p.setString(1,player.toString());try(ResultSet r=p.executeQuery()){return r.next()?new PlayerStats(r.getInt(1),r.getInt(2)):new PlayerStats(0,0);}}
    }
    public synchronized List<Map.Entry<UUID,Integer>> topKillers(int limit)throws SQLException{
        List<Map.Entry<UUID,Integer>> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_uuid,kills FROM player_stats ORDER BY kills DESC,updated_at ASC LIMIT ?")){p.setInt(1,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(Map.entry(UUID.fromString(r.getString(1)),r.getInt(2)));}}return out;
    }
    public synchronized List<Clan> topClans(int limit)throws SQLException{
        List<Clan> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.owner_uuid,c.description,c.bank FROM clans c LEFT JOIN members m ON m.clan_id=c.id GROUP BY c.id ORDER BY COUNT(m.player_uuid) DESC,c.bank DESC LIMIT ?")){p.setInt(1,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(readClan(r));}}return out;
    }
    public synchronized List<Map.Entry<UUID,Integer>> topDeaths(int limit)throws SQLException{
        List<Map.Entry<UUID,Integer>> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT player_uuid,deaths FROM player_stats ORDER BY deaths DESC,updated_at ASC LIMIT ?")){
            p.setInt(1,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(Map.entry(UUID.fromString(r.getString(1)),r.getInt(2)));}
        }return out;
    }
    public record ClanWarCount(Clan clan,int wars){}
    public synchronized List<ClanWarCount> topWarClans(int limit)throws SQLException{
        List<ClanWarCount> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.id,c.name,c.owner_uuid,c.description,c.bank,COUNT(w.id) FROM clans c LEFT JOIN wars w ON (w.clan_a=c.id OR w.clan_b=c.id) AND w.status IN ('ACTIVE','ENDED') GROUP BY c.id ORDER BY COUNT(w.id) DESC,c.name LIMIT ?")){
            p.setInt(1,limit);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new ClanWarCount(readClan(r),r.getInt(6)));}
        }return out;
    }
    public synchronized List<String> activeWarsForClan(long clan)throws SQLException{
        List<String> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT c.name,CASE WHEN w.status='PENDING' AND w.clan_b=? THEN 'INCOMING' WHEN w.status='PENDING' THEN 'OUTGOING' ELSE 'ACTIVE' END FROM wars w JOIN clans c ON c.id=CASE WHEN w.clan_a=? THEN w.clan_b ELSE w.clan_a END WHERE (w.clan_a=? OR w.clan_b=?) AND w.status IN ('ACTIVE','PENDING')")){p.setLong(1,clan);p.setLong(2,clan);p.setLong(3,clan);p.setLong(4,clan);try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1)+"|"+r.getString(2));}}return out;
    }

    private long[] orderedPair(long a,long b){return a<b?new long[]{a,b}:new long[]{b,a};}
    public synchronized boolean requestAlliance(long from,long to)throws SQLException{
        if(from==to||atWar(from,to)||isAllied(from,to))return false;
        try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM alliance_requests WHERE from_clan=? AND to_clan=?")){
            p.setLong(1,to);p.setLong(2,from);try(ResultSet r=p.executeQuery()){if(r.next())return acceptAlliance(from,to);}
        }
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO alliance_requests(from_clan,to_clan,created_at) VALUES(?,?,?)")){
            p.setLong(1,from);p.setLong(2,to);p.setLong(3,System.currentTimeMillis());return p.executeUpdate()>0;
        }
    }
    public synchronized boolean acceptAlliance(long accepting,long requesting)throws SQLException{
        long[] pair=orderedPair(accepting,requesting);
        boolean old=connection.getAutoCommit();connection.setAutoCommit(false);
        try{
            try(PreparedStatement p=connection.prepareStatement("DELETE FROM alliance_requests WHERE from_clan=? AND to_clan=?")){
                p.setLong(1,requesting);p.setLong(2,accepting);if(p.executeUpdate()==0){connection.rollback();return false;}
            }
            try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO alliances(clan_a,clan_b,created_at) VALUES(?,?,?)")){
                p.setLong(1,pair[0]);p.setLong(2,pair[1]);p.setLong(3,System.currentTimeMillis());p.executeUpdate();
            }
            connection.commit();return true;
        }catch(SQLException e){connection.rollback();throw e;}finally{connection.setAutoCommit(old);}
    }
    public synchronized boolean denyAlliance(long accepting,long requesting)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM alliance_requests WHERE from_clan=? AND to_clan=?")){
            p.setLong(1,requesting);p.setLong(2,accepting);return p.executeUpdate()>0;
        }
    }
    public synchronized boolean removeAlliance(long a,long b)throws SQLException{
        long[] pair=orderedPair(a,b);
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM alliances WHERE clan_a=? AND clan_b=?")){
            p.setLong(1,pair[0]);p.setLong(2,pair[1]);return p.executeUpdate()>0;
        }
    }
    public synchronized boolean isAllied(long a,long b)throws SQLException{
        long[] pair=orderedPair(a,b);
        try(PreparedStatement p=connection.prepareStatement("SELECT 1 FROM alliances WHERE clan_a=? AND clan_b=?")){
            p.setLong(1,pair[0]);p.setLong(2,pair[1]);try(ResultSet r=p.executeQuery()){return r.next();}
        }
    }
    public synchronized List<Clan> allies(long clan)throws SQLException{
        List<Clan> out=new ArrayList<>();
        try(PreparedStatement p=connection.prepareStatement("""
            SELECT c.id,c.name,c.owner_uuid,c.description,c.bank FROM alliances a
            JOIN clans c ON c.id=CASE WHEN a.clan_a=? THEN a.clan_b ELSE a.clan_a END
            WHERE a.clan_a=? OR a.clan_b=? ORDER BY c.name
            """)){
            p.setLong(1,clan);p.setLong(2,clan);p.setLong(3,clan);
            try(ResultSet r=p.executeQuery()){while(r.next())out.add(readClan(r));}
        }return out;
    }
    public synchronized List<Clan> incomingAllianceRequests(long clan)throws SQLException{
        List<Clan> out=new ArrayList<>();
        try(PreparedStatement p=connection.prepareStatement("""
            SELECT c.id,c.name,c.owner_uuid,c.description,c.bank FROM alliance_requests q
            JOIN clans c ON c.id=q.from_clan WHERE q.to_clan=? ORDER BY q.created_at
            """)){
            p.setLong(1,clan);try(ResultSet r=p.executeQuery()){while(r.next())out.add(readClan(r));}
        }return out;
    }

    public synchronized String createTelegramCode(UUID player)throws SQLException{
        String code=UUID.randomUUID().toString().replace("-","").substring(0,8).toUpperCase(Locale.ROOT);
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO telegram_codes VALUES(?,?,?)")){
            p.setString(1,player.toString());p.setString(2,code);p.setLong(3,System.currentTimeMillis()+600000L);p.executeUpdate();
        }return code;
    }
    public synchronized Optional<UUID> consumeTelegramCode(String code,String chatId)throws SQLException{
        UUID player=null;
        try(PreparedStatement p=connection.prepareStatement("SELECT player_uuid,expires_at FROM telegram_codes WHERE code=?")){
            p.setString(1,code.toUpperCase(Locale.ROOT));try(ResultSet r=p.executeQuery()){
                if(r.next()&&r.getLong(2)>=System.currentTimeMillis())player=UUID.fromString(r.getString(1));
            }
        }
        if(player==null)return Optional.empty();
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO telegram_links(player_uuid,chat_id) VALUES(?,?)")){
            p.setString(1,player.toString());p.setString(2,chatId);p.executeUpdate();
        }
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM telegram_codes WHERE player_uuid=?")){p.setString(1,player.toString());p.executeUpdate();}
        return Optional.of(player);
    }
    public synchronized void unlinkTelegramChat(String chatId)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM telegram_links WHERE chat_id=?")){p.setString(1,chatId);p.executeUpdate();}
    }
    public synchronized List<String> telegramChatsForClan(long clanId)throws SQLException{
        List<String> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT t.chat_id FROM telegram_links t JOIN members m ON m.player_uuid=t.player_uuid WHERE m.clan_id=?")){
            p.setLong(1,clanId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1));}
        }return out;
    }

    public record Territory(long clanId,String world,int x1,int y1,int z1,int x2,int y2,int z2,int expansions) {
        public boolean contains(org.bukkit.Location l) {
            if(l.getWorld()==null||!world.equals(l.getWorld().getName()))return false;
            return l.getBlockX()>=Math.min(x1,x2)&&l.getBlockX()<=Math.max(x1,x2)
                &&l.getBlockZ()>=Math.min(z1,z2)&&l.getBlockZ()<=Math.max(z1,z2);
        }
    }
    public synchronized void saveTerritory(long clan,String world,int x1,int y1,int z1,int x2,int y2,int z2)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO territories(clan_id,world,x1,y1,z1,x2,y2,z2,expansions) VALUES(?,?,?,?,?,?,?,?,COALESCE((SELECT expansions FROM territories WHERE clan_id=?),0))")){
            p.setLong(1,clan);p.setString(2,world);p.setInt(3,x1);p.setInt(4,y1);p.setInt(5,z1);p.setInt(6,x2);p.setInt(7,y2);p.setInt(8,z2);p.setLong(9,clan);p.executeUpdate();
        }
    }
    public synchronized List<Territory> territories()throws SQLException{
        List<Territory> out=new ArrayList<>();try(PreparedStatement p=connection.prepareStatement("SELECT clan_id,world,x1,y1,z1,x2,y2,z2,expansions FROM territories");ResultSet r=p.executeQuery()){
            while(r.next())out.add(new Territory(r.getLong(1),r.getString(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getInt(8),r.getInt(9)));
        }return out;
    }
    public synchronized Optional<Territory> territoryAt(org.bukkit.Location l)throws SQLException{
        if(l.getWorld()==null)return Optional.empty();
        try(PreparedStatement p=connection.prepareStatement("SELECT clan_id,world,x1,y1,z1,x2,y2,z2,expansions FROM territories WHERE world=? AND MIN(x1,x2)<=? AND MAX(x1,x2)>=? AND MIN(z1,z2)<=? AND MAX(z1,z2)>=? LIMIT 1")){
            p.setString(1,l.getWorld().getName());p.setInt(2,l.getBlockX());p.setInt(3,l.getBlockX());p.setInt(4,l.getBlockZ());p.setInt(5,l.getBlockZ());
            try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(new Territory(r.getLong(1),r.getString(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getInt(8),r.getInt(9))):Optional.empty();}
        }
    }


    public record Progress(int level,int xp,boolean pvpEnabled) {}
    public record ClanHome(String world,double x,double y,double z,float yaw,float pitch) {}
    private void ensureProgress(long clan)throws SQLException {
        try(PreparedStatement p=connection.prepareStatement("INSERT OR IGNORE INTO clan_progress(clan_id,level,xp,pvp_enabled) VALUES(?,1,0,0)")){p.setLong(1,clan);p.executeUpdate();}
    }
    public synchronized Progress progress(long clan)throws SQLException{
        ensureProgress(clan);
        try(PreparedStatement p=connection.prepareStatement("SELECT level,xp,pvp_enabled FROM clan_progress WHERE clan_id=?")){
            p.setLong(1,clan);try(ResultSet r=p.executeQuery()){r.next();return new Progress(r.getInt(1),r.getInt(2),r.getInt(3)!=0);}
        }
    }
    public synchronized int addClanXp(long clan,int amount)throws SQLException{
        if(amount<=0)return progress(clan).level();
        Progress current=progress(clan);int level=current.level(),xp=current.xp()+amount;
        while(level<60 && xp>=level*1000){xp-=level*1000;level++;}
        try(PreparedStatement p=connection.prepareStatement("UPDATE clan_progress SET level=?,xp=? WHERE clan_id=?")){
            p.setInt(1,level);p.setInt(2,xp);p.setLong(3,clan);p.executeUpdate();
        }return level;
    }
    public synchronized boolean setClanPvp(long clan,boolean enabled)throws SQLException{
        ensureProgress(clan);try(PreparedStatement p=connection.prepareStatement("UPDATE clan_progress SET pvp_enabled=? WHERE clan_id=?")){
            p.setInt(1,enabled?1:0);p.setLong(2,clan);return p.executeUpdate()>0;
        }
    }
    public synchronized void setClanHome(long clan,org.bukkit.Location loc)throws SQLException{
        ensureProgress(clan);try(PreparedStatement p=connection.prepareStatement("UPDATE clan_progress SET home_world=?,home_x=?,home_y=?,home_z=?,home_yaw=?,home_pitch=? WHERE clan_id=?")){
            p.setString(1,loc.getWorld().getName());p.setDouble(2,loc.getX());p.setDouble(3,loc.getY());p.setDouble(4,loc.getZ());p.setFloat(5,loc.getYaw());p.setFloat(6,loc.getPitch());p.setLong(7,clan);p.executeUpdate();
        }
    }
    public synchronized Optional<ClanHome> clanHome(long clan)throws SQLException{
        ensureProgress(clan);try(PreparedStatement p=connection.prepareStatement("SELECT home_world,home_x,home_y,home_z,home_yaw,home_pitch FROM clan_progress WHERE clan_id=?")){
            p.setLong(1,clan);try(ResultSet r=p.executeQuery()){if(!r.next()||r.getString(1)==null)return Optional.empty();return Optional.of(new ClanHome(r.getString(1),r.getDouble(2),r.getDouble(3),r.getDouble(4),r.getFloat(5),r.getFloat(6)));}
        }
    }
    public synchronized void saveStoreItem(long clan,int slot,byte[] item)throws SQLException{
        if(slot<0||slot>=54)throw new SQLException("Invalid clan store slot");
        if(item==null){try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_store WHERE clan_id=? AND slot=?")){p.setLong(1,clan);p.setInt(2,slot);p.executeUpdate();}}
        else try(PreparedStatement p=connection.prepareStatement("INSERT OR REPLACE INTO clan_store(clan_id,slot,item) VALUES(?,?,?)")){p.setLong(1,clan);p.setInt(2,slot);p.setBytes(3,item);p.executeUpdate();}
    }
    public synchronized Map<Integer,byte[]> loadStore(long clan)throws SQLException{
        Map<Integer,byte[]> items=new HashMap<>();try(PreparedStatement p=connection.prepareStatement("SELECT slot,item FROM clan_store WHERE clan_id=?")){
            p.setLong(1,clan);try(ResultSet r=p.executeQuery()){while(r.next())items.put(r.getInt(1),r.getBytes(2));}
        }return items;
    }
    public static int memberLimit(int level){if(level<=10)return 5;if(level<=20)return 10;if(level<=30)return 20;if(level<=40)return 30;if(level<=50)return 40;return 50;}
    public static int unlockedStoreSlots(int level){
        // Smooth mixed progression: 1–2 slots per level, exactly 54 by level 60.
        int slots=0;for(int lv=1;lv<=Math.max(1,Math.min(60,level));lv++)slots+=(lv%10==0||lv%10==5)?2:1;
        return Math.min(54,slots);
    }


    public record ClanTag(String tag,String gradientStart,String gradientEnd) {}
    public synchronized Optional<ClanTag> clanTag(long clanId)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("SELECT tag,gradient_start,gradient_end FROM clan_tags WHERE clan_id=?")){
            p.setLong(1,clanId);try(ResultSet r=p.executeQuery()){return r.next()?Optional.of(new ClanTag(r.getString(1),r.getString(2),r.getString(3))):Optional.empty();}
        }
    }
    public synchronized void setClanTag(long clanId,String tag)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("INSERT INTO clan_tags(clan_id,tag,gradient_start,gradient_end) VALUES(?,?, '#00E5FF','#9B5CFF') ON CONFLICT(clan_id) DO UPDATE SET tag=excluded.tag")){
            p.setLong(1,clanId);p.setString(2,tag);p.executeUpdate();
        }
    }
    public synchronized void setClanTagGradient(long clanId,String start,String end)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("UPDATE clan_tags SET gradient_start=?,gradient_end=? WHERE clan_id=?")){
            p.setString(1,start);p.setString(2,end);p.setLong(3,clanId);
            if(p.executeUpdate()==0)throw new SQLException("Сначала установи тег клана.");
        }
    }
    public synchronized void clearClanTag(long clanId)throws SQLException{
        try(PreparedStatement p=connection.prepareStatement("DELETE FROM clan_tags WHERE clan_id=?")){p.setLong(1,clanId);p.executeUpdate();}
    }

    @Override public synchronized void close(){try{if(!connection.isClosed())connection.close();}catch(SQLException e){e.printStackTrace();}}
}