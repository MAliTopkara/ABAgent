import edu.cwru.sepia.action.Action;
import edu.cwru.sepia.action.ActionType;
import edu.cwru.sepia.action.DirectedAction;
import edu.cwru.sepia.action.TargetedAction;
import edu.cwru.sepia.agent.Agent;
import edu.cwru.sepia.environment.model.history.History;
import edu.cwru.sepia.environment.model.state.State;
import edu.cwru.sepia.environment.model.state.Unit;
import edu.cwru.sepia.util.Direction;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;

public class ABAgent extends Agent {
    
    private int depth;
    private int myPlayerNum;
    private int enemyPlayerNum = 1;
    
    // Harita boyutları
    private int xExtent;
    private int yExtent;
    
    public ABAgent(int playernum, String[] args) {
        super(playernum);
        this.myPlayerNum = playernum;
        
        if (args.length > 0) {
            this.depth = Integer.parseInt(args[0]);
        } else {
            this.depth = 3; // Varsayılan derinlik
        }
        
        System.out.println("ABAgent initialized with depth: " + depth);
    }
    
    @Override
    public Map<Integer, Action> initialStep(State.StateView state, History.HistoryView history) {
        this.xExtent = state.getXExtent();
        this.yExtent = state.getYExtent();
        return middleStep(state, history);
    }
    
    @Override
    public Map<Integer, Action> middleStep(State.StateView state, History.HistoryView history) {
        Map<Integer, Action> actions = new HashMap<>();
        
        // Birimlerimizi ve düşman birimlerini al
        List<Integer> myUnitIds = state.getUnitIds(myPlayerNum);
        List<Integer> enemyUnitIds = state.getUnitIds(enemyPlayerNum);
        
        if (myUnitIds.isEmpty() || enemyUnitIds.isEmpty()) {
            return actions;
        }
        
        // Mevcut oyun durumunu oluştur
        GameState currentState = new GameState(state, myUnitIds, enemyUnitIds);
        
        // Alpha-Beta araması yap
        GameStateChild bestMove = alphaBetaSearch(currentState, depth, 
                                                   Double.NEGATIVE_INFINITY, 
                                                   Double.POSITIVE_INFINITY, 
                                                   true);
        
        if (bestMove != null && bestMove.action != null) {
            actions = bestMove.action;
        }
        
        return actions;
    }
    
    @Override
    public void terminalStep(State.StateView state, History.HistoryView history) {
        System.out.println("Game ended!");
    }
    
    @Override
    public void savePlayerData(OutputStream os) {
    }
    
    @Override
    public void loadPlayerData(InputStream is) {
    }
    
    /**
     * Alpha-Beta arama algoritması
     */
    private GameStateChild alphaBetaSearch(GameState state, int depth, 
                                           double alpha, double beta, 
                                           boolean isMaxPlayer) {
        // Terminal durumu veya derinlik sınırına ulaşıldı
        if (depth == 0 || state.isTerminal()) {
            return new GameStateChild(null, state);
        }
        
        List<GameStateChild> children;
        
        if (isMaxPlayer) {
            // MAX oyuncu (Footmen - biz)
            children = generateFootmenMoves(state);
            orderMoves(children, true);
            
            GameStateChild bestChild = null;
            double maxEval = Double.NEGATIVE_INFINITY;
            
            for (GameStateChild child : children) {
                GameStateChild result = alphaBetaSearch(child.state, depth - 1, 
                                                        alpha, beta, false);
                double eval = result.state.getUtility();
                
                if (eval > maxEval) {
                    maxEval = eval;
                    bestChild = child;
                    bestChild.state.setUtility(eval);
                }
                
                alpha = Math.max(alpha, eval);
                if (beta <= alpha) {
                    break; // Beta kesimi
                }
            }
            
            return bestChild;
            
        } else {
            // MIN oyuncu (Archers - düşman)
            children = generateArcherMoves(state);
            orderMoves(children, false);
            
            GameStateChild bestChild = null;
            double minEval = Double.POSITIVE_INFINITY;
            
            for (GameStateChild child : children) {
                GameStateChild result = alphaBetaSearch(child.state, depth - 1, 
                                                        alpha, beta, true);
                double eval = result.state.getUtility();
                
                if (eval < minEval) {
                    minEval = eval;
                    bestChild = child;
                    bestChild.state.setUtility(eval);
                }
                
                beta = Math.min(beta, eval);
                if (beta <= alpha) {
                    break; // Alpha kesimi
                }
            }
            
            return bestChild;
        }
    }
    
    /**
     * Footmen için tüm olası ortak hareketleri üret
     */
    private List<GameStateChild> generateFootmenMoves(GameState state) {
        List<GameStateChild> children = new ArrayList<>();
        
        List<UnitState> footmen = state.getFootmen();
        List<UnitState> archers = state.getArchers();
        
        if (footmen.isEmpty()) {
            return children;
        }
        
        // İlk footman için aksiyonlar
        List<Action> actions1 = getUnitActions(footmen.get(0), archers, state);
        
        if (footmen.size() == 1) {
            // Tek footman
            for (Action a1 : actions1) {
                Map<Integer, Action> actionMap = new HashMap<>();
                actionMap.put(footmen.get(0).id, a1);
                
                GameState newState = state.applyActions(actionMap, true);
                children.add(new GameStateChild(actionMap, newState));
            }
        } else {
            // İki footman - ortak aksiyonlar
            List<Action> actions2 = getUnitActions(footmen.get(1), archers, state);
            
            for (Action a1 : actions1) {
                for (Action a2 : actions2) {
                    // Çakışma kontrolü
                    if (!actionsCollide(footmen.get(0), a1, footmen.get(1), a2)) {
                        Map<Integer, Action> actionMap = new HashMap<>();
                        actionMap.put(footmen.get(0).id, a1);
                        actionMap.put(footmen.get(1).id, a2);
                        
                        GameState newState = state.applyActions(actionMap, true);
                        children.add(new GameStateChild(actionMap, newState));
                    }
                }
            }
        }
        
        return children;
    }
    
    /**
     * Archers için tüm olası ortak hareketleri üret
     */
    private List<GameStateChild> generateArcherMoves(GameState state) {
        List<GameStateChild> children = new ArrayList<>();
        
        List<UnitState> archers = state.getArchers();
        List<UnitState> footmen = state.getFootmen();
        
        if (archers.isEmpty()) {
            return children;
        }
        
        // İlk archer için aksiyonlar
        List<Action> actions1 = getUnitActions(archers.get(0), footmen, state);
        
        if (archers.size() == 1) {
            // Tek archer
            for (Action a1 : actions1) {
                Map<Integer, Action> actionMap = new HashMap<>();
                actionMap.put(archers.get(0).id, a1);
                
                GameState newState = state.applyActions(actionMap, false);
                children.add(new GameStateChild(actionMap, newState));
            }
        } else {
            // İki archer - ortak aksiyonlar
            List<Action> actions2 = getUnitActions(archers.get(1), footmen, state);
            
            for (Action a1 : actions1) {
                for (Action a2 : actions2) {
                    // Çakışma kontrolü
                    if (!actionsCollide(archers.get(0), a1, archers.get(1), a2)) {
                        Map<Integer, Action> actionMap = new HashMap<>();
                        actionMap.put(archers.get(0).id, a1);
                        actionMap.put(archers.get(1).id, a2);
                        
                        GameState newState = state.applyActions(actionMap, false);
                        children.add(new GameStateChild(actionMap, newState));
                    }
                }
            }
        }
        
        return children;
    }
    
    /**
     * Bir birim için olası aksiyonları döndür
     */
    private List<Action> getUnitActions(UnitState unit, List<UnitState> enemies, GameState state) {
        List<Action> actions = new ArrayList<>();
        
        // Hareket aksiyonları: Yukarı, Aşağı, Sol, Sağ
        Direction[] directions = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        
        for (Direction dir : directions) {
            int newX = unit.x + dir.xComponent();
            int newY = unit.y + dir.yComponent();
            
            // Geçerli pozisyon mu?
            if (isValidPosition(newX, newY, state)) {
                actions.add(Action.createPrimitiveMove(unit.id, dir));
            }
        }
        
        // Saldırı aksiyonları
        for (UnitState enemy : enemies) {
            int distance = Math.abs(unit.x - enemy.x) + Math.abs(unit.y - enemy.y);
            
            // Footman için menzil 1, Archer için menzil 4
            int range = unit.isFootman ? 1 : 4;
            
            if (distance <= range) {
                actions.add(Action.createPrimitiveAttack(unit.id, enemy.id));
            }
        }
        
        // Hiç aksiyon yoksa yerinde kal (bir yöne hareket et ama aynı yerde kal)
        if (actions.isEmpty()) {
            actions.add(Action.createPrimitiveMove(unit.id, Direction.NORTH));
        }
        
        return actions;
    }
    
    /**
     * Pozisyon geçerli mi kontrol et
     */
    private boolean isValidPosition(int x, int y, GameState state) {
        if (x < 0 || x >= xExtent || y < 0 || y >= yExtent) {
            return false;
        }
        
        // Başka birim var mı?
        for (UnitState unit : state.getFootmen()) {
            if (unit.x == x && unit.y == y) {
                return false;
            }
        }
        for (UnitState unit : state.getArchers()) {
            if (unit.x == x && unit.y == y) {
                return false;
            }
        }
        
        return true;
    }
    
    /**
     * İki aksiyon çakışıyor mu kontrol et
     */
    private boolean actionsCollide(UnitState unit1, Action a1, UnitState unit2, Action a2) {
        int newX1 = unit1.x;
        int newY1 = unit1.y;
        int newX2 = unit2.x;
        int newY2 = unit2.y;
        
        // Hareket aksiyonlarının yeni pozisyonlarını hesapla
        if (a1.getType() == ActionType.PRIMITIVEMOVE) {
            Direction dir = ((DirectedAction) a1).getDirection();
            newX1 += dir.xComponent();
            newY1 += dir.yComponent();
        }
        
        if (a2.getType() == ActionType.PRIMITIVEMOVE) {
            Direction dir = ((DirectedAction) a2).getDirection();
            newX2 += dir.xComponent();
            newY2 += dir.yComponent();
        }
        
        // Aynı pozisyona mı hareket ediyorlar?
        return (newX1 == newX2 && newY1 == newY2);
    }
    
    /**
     * Hareketleri sırala (iyi hareketler önce)
     */
    private void orderMoves(List<GameStateChild> children, boolean isMaxPlayer) {
        if (isMaxPlayer) {
            // Footmen için: Saldırı > Yaklaşma > Uzaklaşma
            children.sort((c1, c2) -> Double.compare(c2.state.getUtility(), c1.state.getUtility()));
        } else {
            // Archers için: Saldırı > Kaçış > Yaklaşma
            children.sort((c1, c2) -> Double.compare(c1.state.getUtility(), c2.state.getUtility()));
        }
    }
    
    // ==================== İç Sınıflar ====================
    
    /**
     * Oyun durumu sınıfı
     */
    private class GameState {
        private List<UnitState> footmen;
        private List<UnitState> archers;
        private double utility;
        
        public GameState(State.StateView state, List<Integer> footmenIds, List<Integer> archerIds) {
            this.footmen = new ArrayList<>();
            this.archers = new ArrayList<>();
            
            for (Integer id : footmenIds) {
                Unit.UnitView unit = state.getUnit(id);
                if (unit != null) {
                    footmen.add(new UnitState(id, unit.getXPosition(), unit.getYPosition(), 
                                              unit.getHP(), true));
                }
            }
            
            for (Integer id : archerIds) {
                Unit.UnitView unit = state.getUnit(id);
                if (unit != null) {
                    archers.add(new UnitState(id, unit.getXPosition(), unit.getYPosition(), 
                                              unit.getHP(), false));
                }
            }
            
            this.utility = calculateUtility();
        }
        
        public GameState(List<UnitState> footmen, List<UnitState> archers) {
            this.footmen = new ArrayList<>();
            this.archers = new ArrayList<>();
            
            for (UnitState f : footmen) {
                this.footmen.add(new UnitState(f));
            }
            for (UnitState a : archers) {
                this.archers.add(new UnitState(a));
            }
            
            this.utility = calculateUtility();
        }
        
        public List<UnitState> getFootmen() {
            return footmen;
        }
        
        public List<UnitState> getArchers() {
            return archers;
        }
        
        public double getUtility() {
            return utility;
        }
        
        public void setUtility(double utility) {
            this.utility = utility;
        }
        
        public boolean isTerminal() {
            return footmen.isEmpty() || archers.isEmpty();
        }
        
        /**
         * Aksiyonları uygula ve yeni durum döndür
         */
        public GameState applyActions(Map<Integer, Action> actions, boolean isFootmenTurn) {
            List<UnitState> newFootmen = new ArrayList<>();
            List<UnitState> newArchers = new ArrayList<>();
            
            // Mevcut birimleri kopyala
            for (UnitState f : footmen) {
                newFootmen.add(new UnitState(f));
            }
            for (UnitState a : archers) {
                newArchers.add(new UnitState(a));
            }
            
            // Aksiyonları uygula
            for (Map.Entry<Integer, Action> entry : actions.entrySet()) {
                int unitId = entry.getKey();
                Action action = entry.getValue();
                
                UnitState unit = findUnit(unitId, newFootmen, newArchers);
                if (unit == null) continue;
                
                if (action.getType() == ActionType.PRIMITIVEMOVE) {
                    Direction dir = ((DirectedAction) action).getDirection();
                    unit.x += dir.xComponent();
                    unit.y += dir.yComponent();
                    
                } else if (action.getType() == ActionType.PRIMITIVEATTACK) {
                    int targetId = ((TargetedAction) action).getTargetId();
                    UnitState target = findUnit(targetId, newFootmen, newArchers);
                    
                    if (target != null) {
                        // Hasar hesapla
                        int damage = unit.isFootman ? 11 : 9; // baseAttack + piercingAttack
                        target.hp -= damage;
                        
                        // Ölü birimi kaldır
                        if (target.hp <= 0) {
                            if (target.isFootman) {
                                newFootmen.removeIf(f -> f.id == targetId);
                            } else {
                                newArchers.removeIf(a -> a.id == targetId);
                            }
                        }
                    }
                }
            }
            
            return new GameState(newFootmen, newArchers);
        }
        
        private UnitState findUnit(int id, List<UnitState> footmen, List<UnitState> archers) {
            for (UnitState f : footmen) {
                if (f.id == id) return f;
            }
            for (UnitState a : archers) {
                if (a.id == id) return a;
            }
            return null;
        }
        
        /**
         * Değerlendirme fonksiyonu - Durumun ne kadar iyi olduğunu hesapla
         */
        private double calculateUtility() {
            if (archers.isEmpty()) {
                return Double.MAX_VALUE; // Kazandık!
            }
            if (footmen.isEmpty()) {
                return Double.MIN_VALUE; // Kaybettik!
            }
            
            double utility = 0;
            
            // 1. Mesafe faktörü - Archer'lara yakın olmak iyi
            double totalDistance = 0;
            for (UnitState f : footmen) {
                double minDist = Double.MAX_VALUE;
                for (UnitState a : archers) {
                    double dist = Math.abs(f.x - a.x) + Math.abs(f.y - a.y);
                    minDist = Math.min(minDist, dist);
                }
                totalDistance += minDist;
            }
            // Mesafe ne kadar az o kadar iyi (negatif ağırlık)
            utility -= totalDistance * 10;
            
            // 2. Can faktörü
            double footmenHP = 0;
            for (UnitState f : footmen) {
                footmenHP += f.hp;
            }
            
            double archerHP = 0;
            for (UnitState a : archers) {
                archerHP += a.hp;
            }
            
            // Bizim canımız yüksek, düşman canı düşük olmalı
            utility += footmenHP * 2;
            utility -= archerHP * 5;
            
            // 3. Archer'ı köşeye sıkıştırma bonusu
            for (UnitState a : archers) {
                int edgeCount = 0;
                if (a.x <= 1) edgeCount++;
                if (a.x >= xExtent - 2) edgeCount++;
                if (a.y <= 1) edgeCount++;
                if (a.y >= yExtent - 2) edgeCount++;
                
                utility += edgeCount * 15;
            }
            
            // 4. Saldırı menzilinde olma bonusu
            for (UnitState f : footmen) {
                for (UnitState a : archers) {
                    int dist = Math.abs(f.x - a.x) + Math.abs(f.y - a.y);
                    if (dist == 1) {
                        utility += 100; // Saldırı pozisyonunda!
                    } else if (dist <= 2) {
                        utility += 30; // Çok yakın
                    }
                }
            }
            
            // 5. Footmen'lerin birlikte hareket etme bonusu (koordinasyon)
            if (footmen.size() == 2) {
                int footmenDist = Math.abs(footmen.get(0).x - footmen.get(1).x) + 
                                 Math.abs(footmen.get(0).y - footmen.get(1).y);
                if (footmenDist <= 4) {
                    utility += 20; // Birlikte hareket ediyorlar
                }
            }
            
            // 6. Archer'ın ateş hattından kaçınma
            for (UnitState f : footmen) {
                for (UnitState a : archers) {
                    int dist = Math.abs(f.x - a.x) + Math.abs(f.y - a.y);
                    if (dist > 1 && dist <= 4) {
                        // Archer menzilindeyiz ama saldıramıyoruz - kötü
                        utility -= 25;
                    }
                }
            }
            
            return utility;
        }
    }
    
    /**
     * Birim durumu sınıfı
     */
    private class UnitState {
        int id;
        int x;
        int y;
        int hp;
        boolean isFootman;
        
        public UnitState(int id, int x, int y, int hp, boolean isFootman) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.hp = hp;
            this.isFootman = isFootman;
        }
        
        public UnitState(UnitState other) {
            this.id = other.id;
            this.x = other.x;
            this.y = other.y;
            this.hp = other.hp;
            this.isFootman = other.isFootman;
        }
    }
    
    /**
     * Oyun durumu ve aksiyon çifti
     */
    private class GameStateChild {
        Map<Integer, Action> action;
        GameState state;
        
        public GameStateChild(Map<Integer, Action> action, GameState state) {
            this.action = action;
            this.state = state;
        }
    }
}