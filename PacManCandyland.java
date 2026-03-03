
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Random;
import javax.swing.*;

public class PacManCandyland extends JPanel implements ActionListener, KeyListener {

    ArrayList<Ripple> ripples = new ArrayList<>();

    class Ripple {

        int x, y;
        int currentRadius = 0;
        int maxRadius = 200; // Matches your exact radius + 100 range!
        int alpha = 200;

        public Ripple(int x, int y) {
            this.x = x;
            this.y = y;
        }

        public void update() {
            currentRadius += 5; // Precisely timed to hit max range in 40 frames
            alpha -= 5;         // Fades out perfectly at the edge
            if (alpha < 0) {
                alpha = 0;
            }
        }

        public boolean isDone() {
            return alpha <= 0 || currentRadius >= maxRadius;
        }
    }

    class MouseHandler extends MouseAdapter {

        @Override
        public void mouseMoved(MouseEvent e) {
            if (!gameOver && !mapComplete) {
                return;
            }

            // Check hover state for animations
            restartButton.setHovered(restartButton.contains(e.getX(), e.getY()));
            menuButton.setHovered(menuButton.contains(e.getX(), e.getY()));
            repaint(); // Redraw to show the hover color change
        }

        @Override
        public void mousePressed(MouseEvent e) {
            if (!gameOver && !mapComplete) {
                return;
            }

            if (restartButton.contains(e.getX(), e.getY())) {
                restartButton.setPressed(true);
            }
            if (menuButton.contains(e.getX(), e.getY())) {
                menuButton.setPressed(true);
            }
            repaint(); // Redraw to show the "pressed" down state
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (!gameOver && !mapComplete) {
                return;
            }

            restartButton.setPressed(false);
            menuButton.setPressed(false);

            // ACTUAL CLICK LOGIC
            if (restartButton.contains(e.getX(), e.getY())) {
                System.out.println("Restart Clicked!");
                gameOver = false;
                mapComplete = false;
                score = 0;
                lives = 3;
                round = 1;
                collectedSpecialPellets.clear();
                revealState = false;
                revealTime = 0;
                freezeState = false;
                freezeTime = 0;
                continueToNextRound();
                for (Block ghost : ghosts) {
                    char newDirection = getNewRandomDirection(ghost);
                    ghost.updateDirection(newDirection);
                }
            }
            if (menuButton.contains(e.getX(), e.getY())) {
                System.out.println("Menu Clicked!");
                app.returnToMenu();
            }
            repaint();
        }
    }

    class AStarNode implements Comparable<AStarNode> {

        int x;
        int y;
        int hCost;
        int gCost;
        int fCost;
        AStarNode parent;

        public AStarNode(int x, int y, AStarNode parent) {
            this.x = x;
            this.y = y;
            this.parent = parent;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof AStarNode)) {
                return false;
            }
            AStarNode other = (AStarNode) obj;
            return this.x == other.x && this.y == other.y;
        }

        @Override
        public int hashCode() {
            return 31 * x + y;
        }

        @Override
        public int compareTo(AStarNode other) {
            return Integer.compare(this.fCost, other.fCost); // lowest f-cost first
        }

    }

    public ArrayList<AStarNode> aStar(Block start, Block target) {
        PriorityQueue<AStarNode> openSet = new PriorityQueue<>();
        HashSet<AStarNode> closedSet = new HashSet<>();
        AStarNode startNode = new AStarNode(start.x, start.y, null);
        startNode.gCost = 0;
        startNode.hCost = Math.abs(start.x - target.x) / 32 + Math.abs(start.y - target.y) / 32;
        startNode.fCost = startNode.gCost + startNode.hCost;
        openSet.add(startNode);

        while (!openSet.isEmpty()) {
            AStarNode current = openSet.poll();
            if (closedSet.contains(current)) {
                continue;
            }

            if (current.x == target.x && current.y == target.y) {
                // Retrace path
                ArrayList<AStarNode> path = new ArrayList<>();
                AStarNode temp = current;
                while (temp != null) {
                    path.add(0, temp);
                    temp = temp.parent;
                }
                return path;
            }

            closedSet.add(current);

            int[] dx = {0, 0, -tileSize, tileSize};
            int[] dy = {-tileSize, tileSize, 0, 0};

            for (int i = 0; i < 4; i++) {
                int newX = current.x + dx[i];
                int newY = current.y + dy[i];

                if (isInBounds(newX, newY) && !isWall(newX, newY)) {
                    AStarNode neighbor = new AStarNode(newX, newY, current);
                    neighbor.gCost = current.gCost + 1;
                    neighbor.hCost = Math.abs(newX - target.x) / 32 + Math.abs(newY - target.y) / 32;
                    neighbor.fCost = neighbor.gCost + neighbor.hCost;

                    if (!closedSet.contains(neighbor)) {
                        openSet.add(neighbor);
                    }
                }
            }
        }
        return null; // no path found
    }

    public char getAStarDirection(Block ghost, Block target) {
        ArrayList<AStarNode> path = aStar(ghost, target);

        if (path == null || path.size() < 2) {
            return getNewRandomDirection(ghost);
        }

        AStarNode current = path.get(0);
        AStarNode next = path.get(1);

        if (next.x > current.x) {
            return 'R';
        }
        if (next.x < current.x) {
            return 'L';
        }
        if (next.y > current.y) {
            return 'D';
        }
        if (next.y < current.y) {
            return 'U';
        }

        return ghost.direction;
    }

    public boolean isInBounds(int x, int y) {
        return x >= 0 && x < boardWidth && y >= 0 && y < boardHeight;
    }

    public boolean isWall(int x, int y) {
        for (Block wall : walls) {
            if (x >= wall.x && x < wall.x + wall.width && y >= wall.y && y < wall.y + wall.height) {
                return true;
            }
        }
        return false;
    }

    class Block {

        String name;
        int x;
        int y;
        int width;
        int height;
        Image image;
        Image shadowImage;
        Image outlineImage;

        int startX;
        int startY;

        int speedX = 0;
        int speedY = 0;
        char direction = 'U';

        public Block(String name, Image image, int x, int y, int width, int height) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.image = image;
            this.width = width;
            this.height = height;
            this.startX = x;
            this.startY = y;

            if (name.equals("wall")) {
                this.shadowImage = generateShadow(image);
            } else if (name.equals("food") || name.equals("freeze") || name.equals("speed") || name.equals("reveal") || name.equals("classic") || name.equals("slow")) {
                this.outlineImage = generateSilhouette(image, new Color(0, 0, 0, 180)); // Dark, mostly solid black
            }
        }

        void updateDirection(char direction) {
            this.direction = direction;
            updateSpeed();
        }

        void updateSpeed() {
            int targetSpeed = tileSize / 4;

            if (eatGhostState || slowState) {
                targetSpeed = tileSize / 8;
            }

            if (freezeState) {
                targetSpeed = 0;
            }

            if (this.direction == 'R') {
                this.speedX = targetSpeed;
                this.speedY = 0;
            } else if (this.direction == 'L') {
                this.speedX = -targetSpeed;
                this.speedY = 0;
            } else if (this.direction == 'U') {
                this.speedX = 0;
                this.speedY = -targetSpeed;
            } else if (this.direction == 'D') {
                this.speedX = 0;
                this.speedY = targetSpeed;
            }
        }

        void reset() {
            this.x = this.startX;
            this.y = this.startY;
        }

    }

    private int rowCount = 19;
    private int columnCount = 29;
    private int tileSize = 32;
    private int boardWidth = columnCount * tileSize;
    private int boardHeight = rowCount * tileSize;

    private Image wallImage;
    private Image wallImageY;
    private Image wallImageV;
    private Image floorImage;

    private Image tabletImage = new ImageIcon(getClass().getResource("./images/skillTablet.png")).getImage();
    private Image cyanGhostImage;
    private Image pinkGhostImage;
    private Image orangeGhostImage;
    private Image redGhostImage;

    private Image whiteGhost;
    private Image foodImage;

    private Image candyBannerImage;
    private Image candyBottomBanner;
    private Image candyHeart;

    private Image textBoxImage = new ImageIcon(getClass().getResource("./images/candylandTextBox.png")).getImage();
    private Image textBoxShadow = new ImageIcon(getClass().getResource("./images/candylandTextBoxShadow.png")).getImage();
    private Image pacmanRightImage = new ImageIcon(getClass().getResource("./images/pacManCandylandRight1.png")).getImage();

    private String[] tileMap = {
        "TJJJJKJJJJJJJJKJJJJJJJJKJJJJF",
        "Ls   V        V        V   sM",
        "L NW GHW NHHW U NHHW NHA NW M",
        "L                           M",
        "TW NHHHW Q NHHHHHW Q NHHHW NF",
        "Ls       V         V       sM",
        "GF THHHF THHHW NHHHF THHHF TA",
        " V V000V V         V V000V V ",
        "HA GHHHA U NHWrNHW U GHHHA GH",
        "             bpo             ",
        "HF THHHF Q NHHHHHW Q THHHF TH",
        " V V000V V         V V000V V ",
        "TA GHHHA GW NHIHW NA GHHHA GF",
        "Ls            V            sM",
        "TW Q Q NF NHW U NHW TW Q Q NF",
        "L  V V  V     P     V  V V  M",
        "L NA GW U NW NHW NW U NA GW M",
        "Ls                         sM",
        "GXXXXXXXXXXXXXXXXXXXXXXXXXXXA"
    };

    HashSet<Block> walls = new HashSet<>();
    HashSet<Block> foods = new HashSet<>();
    HashSet<Block> ghosts = new HashSet<>();
    HashSet<Block> floors = new HashSet<>();

    Block pacman;
    Block pacmanCover;
    private Image[] pacmanRightImages = new Image[6];
    private Image[] pacmanLeftImages = new Image[6];
    private Image[] pacmanUpImages = new Image[6];
    private Image[] pacmanDownImages = new Image[6];

    private Image[] cyanDownImages = new Image[4];
    private Image[] cyanLeftImages = new Image[4];
    private Image[] cyanUpImages = new Image[4];
    private Image[] cyanRightImages = new Image[4];

    private Image[] orangeDownImages = new Image[4];
    private Image[] orangeLeftImages = new Image[4];
    private Image[] orangeUpImages = new Image[4];
    private Image[] orangeRightImages = new Image[4];

    private Image[] pinkDownImages = new Image[4];
    private Image[] pinkLeftImages = new Image[4];
    private Image[] pinkUpImages = new Image[4];
    private Image[] pinkRightImages = new Image[4];

    private Image[] redDownImages = new Image[4];
    private Image[] redLeftImages = new Image[4];
    private Image[] redUpImages = new Image[4];
    private Image[] redRightImages = new Image[4];

    Timer gameLoop;
    Random random = new Random();
    char[] directions = {'U', 'D', 'L', 'R'};
    String[] pellets = {"freeze", "speed", "reveal", "classic", "slow"};
    Image[] pelletImages = {
        new ImageIcon(getClass().getResource("./images/popsicle.png")).getImage(),
        new ImageIcon(getClass().getResource("./images/chocolate.png")).getImage(),
        new ImageIcon(getClass().getResource("./images/lollipop.png")).getImage(),
        new ImageIcon(getClass().getResource("./images/star.png")).getImage(),
        new ImageIcon(getClass().getResource("./images/candyWrap.png")).getImage()
    };
    char reqDirection = 'P';
    char currentDirection = 'P';
    int score = 0;
    int lives = 3;
    boolean gameOver = false;
    boolean inBuffSelection = false;
    boolean buffSelectionDone = false;
    boolean mapComplete = false;
    boolean inRoundTransition = false;
    boolean eatGhostState = false;
    boolean freezeState = false;
    boolean speedState = false;
    boolean revealState = false;
    boolean slowState = false;

    ArrayList<Image> collectedSpecialPellets = new ArrayList<>();

    /**
     * Null-safe image loader. Returns null instead of throwing NPE when the
     * resource file doesn't exist in the images folder.
     */
    private static Image safeLoadImage(String path) {
        try {
            java.net.URL url = PacManCandyland.class.getResource(path);
            if (url == null) {
                return null;
            }
            return new ImageIcon(url).getImage();
        } catch (Exception e) {
            return null;
        }
    }

    private Image AImage = safeLoadImage("./images/A.png");
    private Image CImage = safeLoadImage("./images/C.png");
    private Image DImage = safeLoadImage("./images/D.png");
    private Image EImage = safeLoadImage("./images/E.png");
    private Image FImage = safeLoadImage("./images/F.png");
    private Image GImage = safeLoadImage("./images/G.png");
    private Image HImage = safeLoadImage("./images/H.png");
    private Image IImage = safeLoadImage("./images/I.png");
    private Image JImage = safeLoadImage("./images/J.png");
    private Image KImage = safeLoadImage("./images/K.png");
    private Image LImage = safeLoadImage("./images/L.png");
    private Image MImage = safeLoadImage("./images/M.png");
    private Image NImage = safeLoadImage("./images/N.png");
    private Image OImage = safeLoadImage("./images/O.png");
    private Image QImage = safeLoadImage("./images/Q.png");
    private Image TImage = safeLoadImage("./images/T.png");
    private Image UImage = safeLoadImage("./images/U.png");
    private Image VImage = safeLoadImage("./images/V.png");
    private Image XImage = safeLoadImage("./images/X.png");
    private Image WImage = safeLoadImage("./images/W.png");

    int scaredTime = 0;
    int AStarInterval = 300;
    int freezeTime = 0;
    int speedTime = 0;
    int revealTime = 0;
    int proximityRevealInterval = 60;
    int slowTime = 0;
    int speed;
    int roundDelayTime = 140;
    int round = 5;

    PixelButton restartButton;
    PixelButton menuButton;
    private App app;

    public PacManCandyland(App app) {
        this.app = app;
        MouseHandler handler = new MouseHandler();
        this.addMouseListener(handler);
        this.addMouseMotionListener(handler);
        // Create a "Restart" button centered on screen
        // Assuming you have 'boardWidth' and 'boardHeight'
        int buttonWidth = 80;
        int buttonHeight = 30;
        int centerX = (boardWidth - buttonWidth) / 2;

        // Place it slightly below the text box
        restartButton = new PixelButton("RETRY", centerX - 60, boardHeight / 2 + 20, buttonWidth, buttonHeight, FontLoader.pixelFont.deriveFont(10f));
        menuButton = new PixelButton("MENU", centerX + 60, boardHeight / 2 + 20, buttonWidth, buttonHeight, FontLoader.pixelFont.deriveFont(10f));
        FontLoader.loadFont();
        setPreferredSize(new Dimension(boardWidth, boardHeight));
        setBackground(Color.BLACK);
        addKeyListener(this);
        setFocusable(true);

        candyHeart = new ImageIcon(getClass().getResource("./images/candyHeart.png")).getImage();
        candyBannerImage = new ImageIcon(getClass().getResource("./images/candyBanner.png")).getImage();
        candyBottomBanner = new ImageIcon(getClass().getResource("./images/candyBottomBanner.png")).getImage();

        whiteGhost = new ImageIcon(getClass().getResource("./images/whiteGhost.png")).getImage();
        foodImage = new ImageIcon(getClass().getResource("./images/pellet.png")).getImage();
        wallImage = new ImageIcon(getClass().getResource("./images/candyWall1.png")).getImage();
        wallImageY = new ImageIcon(getClass().getResource("./images/candyWall2.png")).getImage();
        wallImageV = new ImageIcon(getClass().getResource("./images/candylandVerticalWall.png")).getImage();

        floorImage = new ImageIcon(getClass().getResource("./images/candylandFloor.png")).getImage();
        cyanGhostImage = new ImageIcon(getClass().getResource("./images/cyanGhostBaseRight1.png")).getImage();
        pinkGhostImage = new ImageIcon(getClass().getResource("./images/pinkGhostBaseRight1.png")).getImage();
        orangeGhostImage = new ImageIcon(getClass().getResource("./images/orangeGhostBaseRight1.png")).getImage();
        redGhostImage = new ImageIcon(getClass().getResource("./images/redGhostBaseRight1.png")).getImage();

        for (int i = 0; i < 6; i++) {
            pacmanRightImages[i] = new ImageIcon(getClass().getResource("./images/pacManCandylandRight" + (i + 1) + ".png")).getImage();
            pacmanLeftImages[i] = new ImageIcon(getClass().getResource("./images/pacManCandylandLeft" + (i + 1) + ".png")).getImage();
            pacmanUpImages[i] = new ImageIcon(getClass().getResource("./images/pacManCandylandUp" + (i + 1) + ".png")).getImage();
            if (i < 4) {
                pacmanDownImages[i] = new ImageIcon(getClass().getResource("./images/pacManCandylandDown" + (i + 1) + ".png")).getImage();
                cyanDownImages[i] = new ImageIcon(getClass().getResource("./images/cyanGhostBaseDown" + (i + 1) + ".png")).getImage();
                cyanLeftImages[i] = new ImageIcon(getClass().getResource("./images/cyanGhostBaseLeft" + (i + 1) + ".png")).getImage();
                cyanUpImages[i] = new ImageIcon(getClass().getResource("./images/cyanGhostBaseUp" + (i + 1) + ".png")).getImage();
                cyanRightImages[i] = new ImageIcon(getClass().getResource("./images/cyanGhostBaseRight" + (i + 1) + ".png")).getImage();
                orangeDownImages[i] = new ImageIcon(getClass().getResource("./images/orangeGhostBaseDown" + (i + 1) + ".png")).getImage();
                orangeLeftImages[i] = new ImageIcon(getClass().getResource("./images/orangeGhostBaseLeft" + (i + 1) + ".png")).getImage();
                orangeUpImages[i] = new ImageIcon(getClass().getResource("./images/orangeGhostBaseUp" + (i + 1) + ".png")).getImage();
                orangeRightImages[i] = new ImageIcon(getClass().getResource("./images/orangeGhostBaseRight" + (i + 1) + ".png")).getImage();
                pinkDownImages[i] = new ImageIcon(getClass().getResource("./images/pinkGhostBaseDown" + (i + 1) + ".png")).getImage();
                pinkLeftImages[i] = new ImageIcon(getClass().getResource("./images/pinkGhostBaseLeft" + (i + 1) + ".png")).getImage();
                pinkUpImages[i] = new ImageIcon(getClass().getResource("./images/pinkGhostBaseUp" + (i + 1) + ".png")).getImage();
                pinkRightImages[i] = new ImageIcon(getClass().getResource("./images/pinkGhostBaseRight" + (i + 1) + ".png")).getImage();
                redDownImages[i] = new ImageIcon(getClass().getResource("./images/redGhostBaseDown" + (i + 1) + ".png")).getImage();
                redLeftImages[i] = new ImageIcon(getClass().getResource("./images/redGhostBaseLeft" + (i + 1) + ".png")).getImage();
                redUpImages[i] = new ImageIcon(getClass().getResource("./images/redGhostBaseUp" + (i + 1) + ".png")).getImage();
                redRightImages[i] = new ImageIcon(getClass().getResource("./images/redGhostBaseRight" + (i + 1) + ".png")).getImage();
            }

        }

        loadMap();
        for (Block ghost : ghosts) {
            char newDirection = getNewRandomDirection(ghost);
            if (!eatGhostState && !freezeState && !slowState) {
                ghost.updateDirection(newDirection);
            }
        }

        gameLoop = new Timer(50, this);
        gameLoop.start();
        continueToNextRound();

    }

    private char getNewRandomDirection(Block ghost) {
        java.util.List<Character> validMoves = new java.util.ArrayList<>();
        for (char dir : directions) {
            // Don't immediately reverse direction (optional, looks smoother)
            if (dir == 'U' && ghost.direction == 'D') {
                continue;
            }
            if (dir == 'D' && ghost.direction == 'U') {
                continue;
            }
            if (dir == 'L' && ghost.direction == 'R') {
                continue;
            }
            if (dir == 'R' && ghost.direction == 'L') {
                continue;
            }

            // check where this direction leads
            int nextX = ghost.x;
            int nextY = ghost.y;
            if (dir == 'U') {
                nextY -= tileSize / 4;
            }
            if (dir == 'D') {
                nextY += tileSize / 4;
            }
            if (dir == 'L') {
                nextX -= tileSize / 4;
            }
            if (dir == 'R') {
                nextX += tileSize / 4;
            }

            for (Block wall : walls) {

            }
            if (!checkWallCollision(nextX, nextY) && !checkGhostCollision(ghost, nextX, nextY)) {
                validMoves.add(dir);
            }
        }

        // If dead end, we MUST reverse
        if (validMoves.isEmpty()) {
            if (ghost.direction == 'U') {
                return 'D';
            }
            if (ghost.direction == 'D') {
                return 'U';
            }
            if (ghost.direction == 'L') {
                return 'R';
            }
            if (ghost.direction == 'R') {
                return 'L';
            }
        }

        // Pick a random VALID move
        return validMoves.get(random.nextInt(validMoves.size()));
    }

    public void loadMap() {
        walls = new HashSet<Block>();
        foods = new HashSet<Block>();
        ghosts = new HashSet<Block>();
        floors = new HashSet<Block>();
        if (round == 2) {
            AStarInterval = 600;
        } else if (round == 3) {
            AStarInterval = 400;
        } else if (round >= 4) {
            AStarInterval = 200;
        }

        for (int r = 0; r < rowCount; r++) {
            for (int c = 0; c < columnCount; c++) {
                String row = tileMap[r];
                char tileMapChar = row.charAt(c);

                int x = c * tileSize;
                int y = r * tileSize;

                Block floorTile = new Block("floorTile", floorImage, x, y, tileSize, tileSize);
                floors.add(floorTile);

                if ("TLIHKFVGANWMQJUXx".indexOf(tileMapChar) >= 0) {
                    Image img = getCharWallImage(tileMapChar);
                    walls.add(new Block("wall", img, x, y, tileSize, tileSize));
                } else if (tileMapChar == 'b') {
                    Block ghost = new Block("cyanGhost", cyanGhostImage, x, y, tileSize, tileSize);
                    ghosts.add(ghost);
                } else if (tileMapChar == 'o') {
                    Block ghost = new Block("orangeGhost", orangeGhostImage, x, y, tileSize, tileSize);
                    ghosts.add(ghost);
                } else if (tileMapChar == 'p') {
                    Block ghost = new Block("pinkGhost", pinkGhostImage, x, y, tileSize, tileSize);
                    ghosts.add(ghost);
                } else if (tileMapChar == 'r') {
                    Block ghost = new Block("redGhost", redGhostImage, x, y, tileSize, tileSize);
                    ghosts.add(ghost);
                } else if (tileMapChar == 'P') {
                    pacman = new Block("pacman", pacmanRightImages[0], x, y, tileSize, tileSize);
                    pacmanCover = new Block("pacmanCover", pacmanRightImages[0], x - 12, y - 9, 50, 50);
                } else if (tileMapChar == ' ') {

                    if (c > 0 && c < columnCount - 1) {
                        Block food = new Block("food", foodImage, x + 14, y + 14, 4, 4);
                        foods.add(food);
                    }
                } else if (tileMapChar == 's') {
                    int pelletTypeNum = random.nextInt(pellets.length);
                    String pelletType = pellets[pelletTypeNum];
                    Image pelletImage = pelletImages[pelletTypeNum];
                    Block food = new Block(pelletType, pelletImage, x + 8, y + 8, 16, 16);
                    foods.add(food);
                }

            }
        }
    }

    private Image getCharWallImage(char c) {
        Image img = null;
        switch (c) {
            case 'T' ->
                img = TImage;
            case 'H' ->
                img = HImage;
            case 'K' ->
                img = KImage;
            case 'F' ->
                img = FImage;
            case 'V' ->
                img = VImage;
            case 'G' ->
                img = GImage;
            case 'L' ->
                img = LImage;
            case 'A' ->
                img = AImage;
            case 'M' ->
                img = MImage;
            case 'J' ->
                img = JImage;
            case 'I' ->
                img = IImage;
            case 'N' ->
                img = NImage;
            case 'W' ->
                img = WImage;
            case 'Q' ->
                img = QImage;
            case 'U' ->
                img = UImage;
            case 'X' ->
                img = XImage;
        }
        return (img != null) ? img : wallImage;
    }

    public void drawPromptBox(Graphics g, String message, int x, int y, int width, int height) {
        Graphics2D g2d = (Graphics2D) g;

        g2d.setColor(new Color(0, 0, 0, 100));
        g2d.fillRoundRect(x + 5, y + 5, width, height, 20, 20);

        g2d.setColor(new Color(45, 25, 20, 230));
        g2d.fillRoundRect(x, y, width, height, 20, 20);

        g2d.setStroke(new BasicStroke(4));
        g2d.setColor(new Color(255, 150, 200));
        g2d.drawRoundRect(x, y, width, height, 20, 20);

        // 4. Draw the Text
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font("Monospaced", Font.BOLD, 18));

        // Center the text inside the box
        FontMetrics fm = g2d.getFontMetrics();
        int textX = x + (width - fm.stringWidth(message)) / 2;
        int textY = y + (height - fm.getHeight()) / 2 + fm.getAscent();

        g2d.drawString(message, textX, textY);

        g2d.drawImage(pacmanRightImage, x + 10, y + (height / 2) - 15, 30, 30, null);
    }

    public void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (FontLoader.pixelFont != null) {
            g.setFont(FontLoader.pixelFont.deriveFont(12f));
        }

        Graphics2D g2d = (Graphics2D) g;
        Area darkness = new Area(new Rectangle2D.Double(0, 0, getWidth(), getHeight()));
        draw(g);
        if (pacman == null) {
            return;
        }
        int radius = 100; // The radius in pixels (not tiles!)
        double x = pacman.x - radius + 10;
        double y = pacman.y - radius + 15;

        Shape lightCircle = new Ellipse2D.Double(x, y, radius * 2, radius * 2);
        Area light = new Area(lightCircle);

        darkness.subtract(light);

        int heartSize = 30;
        int spacing = 5;
        int startX = 20;
        int startY = 10;

        for (int i = 0; i < lives; i++) {
            int heartX = startX + i * (heartSize + spacing);
            int heartY = startY;

            g.drawImage(candyHeart, heartX, heartY, heartSize, heartSize, null);
        }

        g.setColor(Color.BLACK);
        g.setFont(FontLoader.pixelFont != null ? FontLoader.pixelFont.deriveFont(12f) : new Font("Monospaced", Font.BOLD, 12));

        String pelletText = "Score: " + score;

        FontMetrics fm = g.getFontMetrics();
        int textX = 795;
        int textY = 20;
        g.drawString(pelletText, textX, textY);

        if (candyBannerImage != null) {
            int bannerWidth = 500;
            int bannerHeight = 120;

            int bannerX = 215;
            int bannerY = 2;

            g.drawImage(candyBannerImage, bannerX, bannerY, bannerWidth, bannerHeight, null);
        }

        if (candyBottomBanner != null) {
            int bannerWidth = 950;
            int bannerHeight = 300;

            int bannerX = (getWidth() - bannerWidth) / 2;
            int bannerY = getHeight() - bannerHeight;

            g.drawImage(candyBottomBanner, bannerX, bannerY, bannerWidth, bannerHeight, null);
        }

        int pelletSize = 60;
        int pelletX = 440;
        int pelletY = getHeight() - 65;

        for (int i = 0; i < collectedSpecialPellets.size(); i++) {
            int sPelleteX = pelletX + i * (pelletSize + 10);
            g.drawImage(collectedSpecialPellets.get(i), sPelleteX, pelletY, pelletSize, pelletSize, null);
        }

        g2d.setColor(Color.BLACK);
        if (!revealState && round >= 4 && !inRoundTransition) {
            //g2d.fill(darkness);
            g2d.setStroke(new BasicStroke(2));
            for (Ripple r : ripples) {
                g2d.setColor(new Color(0, 255, 255, r.alpha));
                g2d.drawOval(r.x - r.currentRadius, r.y - r.currentRadius, r.currentRadius * 2, r.currentRadius * 2);
            }
            g2d.setStroke(new BasicStroke(1));
            for (Block ghost : ghosts) {
                double ghostDist = Math.sqrt(
                        Math.pow((ghost.x + ghost.width / 2) - (pacman.x + pacman.width / 2), 2)
                        + Math.pow((ghost.y + ghost.height / 2) - (pacman.y + pacman.height / 2), 2)
                );
                // Flash the ghost when any ripple wave front passes over its position
                for (Ripple r : ripples) {
                    int tolerance = 15;
                    if (Math.abs(r.currentRadius - ghostDist) < tolerance) {
                        g.drawImage(whiteGhost, ghost.x, ghost.y, ghost.width, ghost.height, null);
                        break;
                    }
                }
            }
        }

        if (mapComplete) {
            int boxWidth = 400;
            int boxHeight = 200;
            int boxX = (boardWidth - boxWidth) / 2;
            int boxY = (boardHeight - boxHeight) / 2;
            drawPromptBox(g, "", boxX, boxY, boxWidth, boxHeight);
            String mainText = "Map Complete!";
            g.setColor(Color.YELLOW);
            g.setFont(FontLoader.pixelFont != null ? FontLoader.pixelFont.deriveFont(20f) : new Font("Monospaced", Font.BOLD, 20));
            g.drawString(mainText, boxX + (boxWidth - g.getFontMetrics().stringWidth(mainText)) / 2, boxY + 60);
            String scoreText = "Score: " + score;
            g.setColor(Color.WHITE);
            g.setFont(FontLoader.pixelFont != null ? FontLoader.pixelFont.deriveFont(14f) : new Font("Monospaced", Font.BOLD, 14));
            g.drawString(scoreText, boxX + (boxWidth - g.getFontMetrics().stringWidth(scoreText)) / 2, boxY + 95);
            String subtext = "Next map unlocked!";
            g.setFont(FontLoader.pixelFont != null ? FontLoader.pixelFont.deriveFont(10f) : new Font("Monospaced", Font.BOLD, 10));
            g.drawString(subtext, boxX + (boxWidth - g.getFontMetrics().stringWidth(subtext)) / 2, boxY + 120);
            menuButton.x -= 60;
            menuButton.y += 30;
            menuButton.draw(g);
            menuButton.x += 60;
            menuButton.y -= 30;
        }

        if (gameOver) {
            Graphics2D g2 = (Graphics2D) g;
            java.awt.Composite originalComposite = g2.getComposite();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
            int boxX = boardWidth / 2 - 250;
            int boxY = boardHeight / 2 - 103;
            int shadowOffset = 3; // Shift it down-right by 10 pixels

            // 2. Draw the Shadow Image FIRST (offset slightly)
            // Make sure you loaded 'textBoxShadowImage' just like you loaded 'textBoxImage'
            g.drawImage(textBoxShadow, boxX + shadowOffset, boxY + shadowOffset, 500, 205, null);
            g2.setComposite(originalComposite);
            g.drawImage(textBoxImage, boardWidth / 2 - 250, boardHeight / 2 - 103, 500, 205, null);

            g.setColor(new Color(0, 0, 0, 128));
            String message = "Game Over: " + String.valueOf(score);
            g.drawString(message, boardWidth / 2 - (g.getFontMetrics().stringWidth(message) / 2) + 3, boardHeight / 2 - 5);
            String message2 = "Continue ?";
            g.drawString(message2, boardWidth / 2 - (g.getFontMetrics().stringWidth(message2) / 2) + 3, boardHeight / 2 + 15);
            g.setColor(Color.WHITE);
            g.drawString(message2, boardWidth / 2 - (g.getFontMetrics().stringWidth(message2) / 2), boardHeight / 2 + 14);
            g.drawString(message, boardWidth / 2 - (g.getFontMetrics().stringWidth(message) / 2), boardHeight / 2 - 6);
            restartButton.draw(g);
            menuButton.draw(g);

            activatePowerUp("reveal");
            revealState = true;

        }

        // tablet (incomplete - in progress)
        if (false) {
            int tabWidth = boardWidth / 4 + 20;
            int tabHeight = boardHeight * 3 / 4; // Multiply first, then divide!
            int tabY = (boardHeight - tabHeight) / 2; // Perfectly centers it vertically

            g.setColor(new Color(0, 0, 0, 100));
            g.fillRect(0, 0, boardWidth, boardHeight);

            g.drawImage(tabletImage, boardWidth / 16, tabY, tabWidth, tabHeight, null);
            g.drawImage(tabletImage, boardWidth / 8 + tabWidth - 20, tabY, tabWidth, tabHeight, null);
            g.drawImage(tabletImage, boardWidth - boardWidth / 16 - tabWidth + 20, tabY, tabWidth, tabHeight, null);
        }

        if (inRoundTransition) {
            String roundMessage = "";
            if (roundDelayTime > 120) {
                roundMessage = "Round " + round;
            } else if (roundDelayTime > 100) {
                roundMessage = "Ready";
            } else if (roundDelayTime > 80) {
                roundMessage = "5";
            } else if (roundDelayTime > 60) {
                roundMessage = "4";
            } else if (roundDelayTime > 40) {
                roundMessage = "3";
            } else if (roundDelayTime > 20) {
                roundMessage = "2";
            } else if (roundDelayTime > 0) {
                roundMessage = "Go!";
            }
            g.setColor(new Color(0, 0, 0, 128));
            g.setFont(FontLoader.pixelFont.deriveFont(40f));
            g.drawString(roundMessage, boardWidth / 2 - (g.getFontMetrics().stringWidth(roundMessage) / 2) + 3, boardHeight / 2 + 3);
            g.setColor(Color.WHITE);
            g.setFont(FontLoader.pixelFont.deriveFont(40f));
            g.drawString(roundMessage, boardWidth / 2 - (g.getFontMetrics().stringWidth(roundMessage) / 2), boardHeight / 2);
        }

    }

    public void draw(Graphics g) {
        for (Block floor : floors) {
            g.drawImage(floor.image, floor.x, floor.y, floor.width, floor.height, null);
        }

        for (Block food : foods) {
            if (food.outlineImage != null) {
                g.drawImage(food.outlineImage, food.x - 1, food.y, food.width, food.height, null); // Left
                g.drawImage(food.outlineImage, food.x + 1, food.y, food.width, food.height, null); // Right
                g.drawImage(food.outlineImage, food.x, food.y - 1, food.width, food.height, null); // Up
                g.drawImage(food.outlineImage, food.x, food.y + 1, food.width, food.height, null); // Down
            }
            g.setColor(Color.WHITE);
            g.drawImage(food.image, food.x, food.y, food.width, food.height, null);
        }

        // --- NEW: Draw circular shadows for characters ---
        Graphics2D g2d = (Graphics2D) g;
        g2d.setColor(new Color(0, 0, 0, 100)); // Semi-transparent black

        // Pac-Man's shadow
        if (pacman != null) {
            // x, y, width, height (squished into an oval at the bottom of the tile)
            g2d.fillOval(pacman.x + 4, pacman.y + pacman.height - 6, pacman.width - 8, 12);
        }

        // Ghosts' shadows
        for (Block ghost : ghosts) {
            g2d.fillOval(ghost.x + 4, ghost.y + ghost.height - 6, ghost.width - 8, 12);
        }

        for (Block ghost : ghosts) {
            g.drawImage(ghost.image, ghost.x, ghost.y, ghost.width, ghost.height, null);
        }
        for (Block wall : walls) {
            if (wall.shadowImage != null) {
                g.drawImage(wall.shadowImage, wall.x - 5, wall.y + 5, wall.width, wall.height, null);
            }
        }

        for (Block wall : walls) {
            g.drawImage(wall.image, wall.x, wall.y, wall.width, wall.height, null);
        }
        if (pacmanCover != null) {
            g.drawImage(pacmanCover.image, pacmanCover.x, pacmanCover.y, pacmanCover.width, pacmanCover.height, null);
        }
    }
    private int frameCount = 0;

    private Image generateSilhouette(Image original, Color color) {
        if (original == null) {
            return null;
        }

        int w = original.getWidth(null) > 0 ? original.getWidth(null) : tileSize;
        int h = original.getHeight(null) > 0 ? original.getHeight(null) : tileSize;

        java.awt.image.BufferedImage silhouette = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = silhouette.createGraphics();

        // 1. Draw the original image
        g2d.drawImage(original, 0, 0, null);

        // 2. Use AlphaComposite to paint over the non-transparent pixels
        g2d.setComposite(AlphaComposite.SrcIn);
        g2d.setColor(color);
        g2d.fillRect(0, 0, w, h);

        g2d.dispose();
        return silhouette;
    }

    private Image generateShadow(Image original) {
        if (original == null) {
            return null;
        }

        int w = original.getWidth(null) > 0 ? original.getWidth(null) : tileSize;
        int h = original.getHeight(null) > 0 ? original.getHeight(null) : tileSize;

        java.awt.image.BufferedImage shadow = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = shadow.createGraphics();

        g2d.drawImage(original, 0, 0, null);

        g2d.setComposite(AlphaComposite.SrcIn);
        g2d.setColor(new Color(0, 0, 0, 100)); // Semi-transparent black

        g2d.fillRect(0, 0, w, h);

        g2d.dispose();
        return shadow;
    }

    public void freezeGame() {
        for (Block ghost : ghosts) {
            ghost.speedX = 0;
            ghost.speedY = 0;
        }
    }

    public void continueToNextRound() {
        if (!inBuffSelection) {
            inBuffSelection = true;
        }
        if (!inRoundTransition && !inBuffSelection) {
            inRoundTransition = true;
            loadMap();
            for (Block ghost : ghosts) {
                char newDirection = getNewRandomDirection(ghost);
                ghost.updateDirection(newDirection);
            }
        }
        if (roundDelayTime > 0) {
            roundDelayTime--;
        }
        if (roundDelayTime == 0) {
            inRoundTransition = false;
            roundDelayTime = 140;
        }
    }

    public char getScaredDirection(Block ghost, Block pacman) {

        char bestDir = ghost.direction;
        double maxDist = -1;
        char[] dirs = {'U', 'D', 'L', 'R'};

        for (char dir : dirs) {
            if (dir == 'U' && ghost.direction == 'D') {
                continue;
            }
            if (dir == 'D' && ghost.direction == 'U') {
                continue;
            }
            if (dir == 'L' && ghost.direction == 'R') {
                continue;
            }
            if (dir == 'R' && ghost.direction == 'L') {
                continue;
            }
            int nextX = ghost.x;
            int nextY = ghost.y;

            switch (dir) {
                case 'U' ->
                    nextY -= tileSize / 4;
                case 'D' ->
                    nextY += tileSize / 4;
                case 'L' ->
                    nextX -= tileSize / 4;
                case 'R' ->
                    nextX += tileSize / 4;
                default -> {
                }
            }

            boolean wouldEnterTunnel = false;

            if (nextY == tileSize * 9 || ghost.y == tileSize * 9) {
                if ((dir == 'L' && nextX < tileSize * 2)
                        || (dir == 'R' && nextX > boardWidth - (tileSize * 3))) {
                    wouldEnterTunnel = true;
                }
            }

            if (!checkWallCollision(nextX, nextY) && !wouldEnterTunnel && !checkGhostCollision(ghost, nextX, nextY)) {
                double dist = Math.sqrt(Math.pow(nextX - pacman.x, 2) + Math.pow(nextY - pacman.y, 2));
                if (dist > maxDist) {
                    maxDist = dist;
                    bestDir = dir;
                }
            }
        }
        if (maxDist == -1) {
            switch (ghost.direction) {
                case 'U':
                    bestDir = 'D';
                    break;
                case 'D':
                    bestDir = 'U';
                    break;
                case 'L':
                    bestDir = 'R';
                    break;
                case 'R':
                    bestDir = 'L';
                    break;
                default:
                    break;
            }
        }
        return bestDir;
    }

    public void move() {
        if (round >= 2) {
            AStarInterval--;
        }
        switch (round) {
            case 1 -> {
                if (AStarInterval == -1) {
                    AStarInterval = 1200;

                }
            }
            case 2 -> {
                if (AStarInterval == -1) {
                    AStarInterval = 600;

                }
            }
            case 3 -> {
                if (AStarInterval == -1) {
                    AStarInterval = 400;

                }
            }
            case 4 -> {
                if (AStarInterval == -1) {
                    AStarInterval = 200;

                }
            }
            case 5 -> {
                if (AStarInterval == -1) {
                    AStarInterval = 100;

                }
            }
        }

        if (inRoundTransition) {
            if (roundDelayTime > 0) {
                continueToNextRound();
            }
        }
        if (!gameOver && !inRoundTransition && !mapComplete) {

            java.util.Iterator<Ripple> it = ripples.iterator();
            while (it.hasNext()) {
                Ripple r = it.next();
                r.update();
                if (r.isDone()) {
                    it.remove();
                }
            }

            // Tie the ripple spawn to your existing interval and range
            if (!revealState && round >= 4 && !inRoundTransition) {
                int radius = 100;
                boolean ghostDetected = false;

                // Use your existing range check
                for (Block ghost : ghosts) {
                    double dist = Math.sqrt(Math.pow(ghost.x - pacman.x, 2) + Math.pow(ghost.y - pacman.y, 2));
                    if (dist >= radius && dist < radius + 100) {
                        ghostDetected = true;
                        break;
                    }
                }

                if (ghostDetected) {
                    if (proximityRevealInterval > 0) {
                        proximityRevealInterval--;
                        // Spawn the wave right as the interval cycle begins
                        if (proximityRevealInterval == 59) {
                            ripples.add(new Ripple(pacman.x + pacman.width / 2, pacman.y + pacman.height / 2));
                        }
                        // Reset when it hits 0, just like your original code
                        if (proximityRevealInterval == 0) {
                            proximityRevealInterval = 60;
                        }
                    }
                } else {
                    proximityRevealInterval = 60; // Reset if they leave the zone
                }
            }
            if (foods.isEmpty()) {
                score += 1000;
                if (round == 5) {
                    mapComplete = true;
                    app.unlockNextMap(2);
                } else {
                    round++;
                    continueToNextRound();
                }
            }

            int velocityX = 0;
            int velocityY = 0;
            speed = tileSize / 4; // Default speed

            if (speedTime > 0) {
                speedTime--;
                speed = tileSize / 2;
                if (speedTime == 0) {
                    speed = tileSize / 4;
                    collectedSpecialPellets.clear();
                }
            }

            if (freezeTime > 0) {
                freezeTime--;
                if (freezeTime == 0) {
                    freezeState = false;
                    collectedSpecialPellets.clear();
                    System.out.println("Ghosts unfrozen!");
                    ghosts.forEach(ghost -> ghost.updateSpeed());
                }
            }

            if (revealTime > 0) {
                revealTime--;
                if (revealTime == 0) {
                    revealState = false;
                    collectedSpecialPellets.clear();
                    System.out.println("Ghosts hidden again!");
                }
            }

            if (slowTime > 0) {
                slowTime--;
                if (slowTime == 0) {
                    slowState = false;
                    collectedSpecialPellets.clear();
                    for (Block ghost : ghosts) {
                        ghost.updateSpeed();
                    }
                    System.out.println("Ghosts back to normal speed!");
                }
            }

            if (scaredTime > 0) {
                scaredTime--;
                if (scaredTime == 0) {
                    eatGhostState = false;
                    collectedSpecialPellets.clear();
                    for (Block ghost : ghosts) {
                        ghost.updateSpeed();
                    }
                    System.out.println("Ghosts are normal again!");
                }
            }

            if (reqDirection == 'R') {
                velocityX = speed;
            } else if (reqDirection == 'L') {
                velocityX = -speed;
            } else if (reqDirection == 'U') {
                velocityY = -speed;
            } else if (reqDirection == 'D') {
                velocityY = speed;
            }

            boolean insideTunnel = (pacman.x <= 0 || pacman.x >= boardWidth - pacman.width);

            if (insideTunnel) {
                if (reqDirection == 'U' || reqDirection == 'D') {
                    reqDirection = currentDirection;
                    velocityX = (currentDirection == 'R') ? speed : -speed;
                    velocityY = 0;
                }
            }

            if (reqDirection != 'P' && !checkWallCollision(pacman.x + velocityX, pacman.y + velocityY)) {
                currentDirection = reqDirection;
            }

            velocityX = 0;
            velocityY = 0;

            if (currentDirection == 'R') {
                velocityX = speed;
            } else if (currentDirection == 'L') {
                velocityX = -speed;
            } else if (currentDirection == 'U') {
                velocityY = -speed;
            } else if (currentDirection == 'D') {
                velocityY = speed;
            }

            if (currentDirection != 'P' && !checkWallCollision(pacman.x + velocityX, pacman.y + velocityY)) {
                pacmanCover.x += velocityX;
                pacmanCover.y += velocityY;
                pacman.x += velocityX;
                pacman.y += velocityY;

                if (currentDirection == 'R') {
                    pacmanCover.image = pacmanRightImages[frameCount % 6];
                } else if (currentDirection == 'L') {
                    pacmanCover.image = pacmanLeftImages[frameCount % 6];
                } else if (currentDirection == 'U') {
                    pacmanCover.image = pacmanUpImages[frameCount % 6];
                } else if (currentDirection == 'D') {
                    pacmanCover.image = pacmanDownImages[frameCount % 4];
                }
            }

            if (pacman.x <= 0 - pacman.width) {
                pacman.x = boardWidth;
                pacman.y = tileSize * 9;
                pacmanCover.x = pacman.x - 12;
                pacmanCover.y = pacman.y - 12;
            } else if (pacman.x >= boardWidth) {
                pacman.x = 0 - pacman.width;
                pacman.y = tileSize * 9;
                pacmanCover.x = pacman.x - 12;
                pacmanCover.y = pacman.y - 9;
            }

            // ghost movement
            for (Block ghost : ghosts) {

                boolean ghostInsideTunnelR = (ghost.x <= 0 - ghost.width);
                boolean ghostInsideTunnelL = (ghost.x >= boardWidth);

                if (ghost.x <= 0 - ghost.width) {
                    ghost.x = boardWidth;
                    ghost.y = tileSize * 9;
                    ghost.speedY = 0;
                    ghost.updateDirection('L');
                } else if (ghost.x >= boardWidth) {
                    ghost.x = 0 - ghost.width;
                    ghost.y = tileSize * 9;
                    ghost.speedY = 0;
                    ghost.updateDirection('R');
                }

                if (checkCollision(ghost, pacman) && !eatGhostState) {

                    lives--;
                    if (lives <= 0) {
                        gameOver = true;
                    }
                    resetPositions();
                }

                if (checkCollision(ghost, pacman) && eatGhostState) {
                    score += 200;
                    ghost.reset();
                }

                if (ghost.y == tileSize * 9
                        && ghost.direction != 'U'
                        && ghost.direction != 'D'
                        && ghost.x % tileSize == 0
                        && ghost.x > tileSize * 2
                        && ghost.x < boardWidth - (tileSize * 2)) {

                    ghost.updateDirection('U');
                }

                if (ghost.x % tileSize == 0 && ghost.y % tileSize == 0) {
                    char newDirection = ghost.direction;
                    if (freezeState) {
                        newDirection = ghost.direction;
                    } else if (eatGhostState) {
                        newDirection = getScaredDirection(ghost, pacman);
                    } else if (round == 1 || AStarInterval == 0) {
                        newDirection = getNewRandomDirection(ghost);
                    } else {
                        newDirection = getAStarDirection(ghost, pacman);
                    }
                    ghost.updateDirection(newDirection);
                }

                int dx = ghost.speedX;
                int dy = ghost.speedY;

                if (Math.abs(dx) == tileSize / 4 && ghost.x % (tileSize / 4) != 0) {
                    dx = (dx > 0) ? tileSize / 8 : -tileSize / 8;
                }
                if (Math.abs(dy) == tileSize / 4 && ghost.y % (tileSize / 4) != 0) {
                    dy = (dy > 0) ? tileSize / 8 : -tileSize / 8;
                }

                ghost.x += dx;
                ghost.y += dy;

                if (ghost.name.equals("cyanGhost")) {
                    ghost.image = switch (ghost.direction) {
                        case 'R' ->
                            cyanRightImages[frameCount % 4];
                        case 'L' ->
                            cyanLeftImages[frameCount % 4];
                        case 'U' ->
                            cyanUpImages[frameCount % 4];
                        case 'D' ->
                            cyanDownImages[frameCount % 4];
                        default ->
                            ghost.image;
                    };
                }

                if (ghost.name.equals("redGhost")) {
                    ghost.image = switch (ghost.direction) {
                        case 'R' ->
                            redRightImages[frameCount % 4];
                        case 'L' ->
                            redLeftImages[frameCount % 4];
                        case 'U' ->
                            redUpImages[frameCount % 4];
                        case 'D' ->
                            redDownImages[frameCount % 4];
                        default ->
                            ghost.image;
                    };
                }

                if (ghost.name.equals("pinkGhost")) {
                    ghost.image = switch (ghost.direction) {
                        case 'R' ->
                            pinkRightImages[frameCount % 4];
                        case 'L' ->
                            pinkLeftImages[frameCount % 4];
                        case 'U' ->
                            pinkUpImages[frameCount % 4];
                        case 'D' ->
                            pinkDownImages[frameCount % 4];
                        default ->
                            ghost.image;
                    };
                }

                if (ghost.name.equals("orangeGhost")) {
                    ghost.image = switch (ghost.direction) {
                        case 'R' ->
                            orangeRightImages[frameCount % 4];
                        case 'L' ->
                            orangeLeftImages[frameCount % 4];
                        case 'U' ->
                            orangeUpImages[frameCount % 4];
                        case 'D' ->
                            orangeDownImages[frameCount % 4];
                        default ->
                            ghost.image;
                    };
                }
            }

            Block eatenFood = null;
            for (Block food : foods) {
                if (checkCollision(pacman, food)) {
                    eatenFood = food;
                    if (!food.name.equals("food")) {
                        collectedSpecialPellets.clear();
                        collectedSpecialPellets.add(food.image);
                        activatePowerUp(food.name);
                        score += 50;
                    } else {
                        score += 10;
                    }
                    break;
                }
            }
            if (eatenFood != null) {
                foods.remove(eatenFood);
            }
        }
    }

    public void activatePowerUp(String pelletType) {
        switch (pelletType) {
            case "freeze":
                freezeState = true;
                freezeTime = 200;
                System.out.println("Ghosts frozen!");
                break;
            case "speed":
                speedTime = 200;
                System.out.println("Pacman speed increased!");
                break;
            case "reveal":
                revealState = true;
                revealTime = 200;
                System.out.println("Ghosts revealed!");
                break;
            case "classic":
                scaredTime = 200;
                eatGhostState = true;
                for (Block ghost : ghosts) {
                    ghost.updateSpeed();
                }
                System.out.println("Pacman can eat ghosts!");
                break;
            case "slow":
                slowTime = 200;
                slowState = true;
                for (Block ghost : ghosts) {
                    ghost.updateSpeed();
                }
                System.out.println("Ghosts slowed down!");
                break;
        }

    }

    public void resetPositions() {
        pacman.reset();
        pacmanCover.x = pacman.x - 12;
        pacmanCover.y = pacman.y - 9;
        pacman.speedX = 0;
        pacman.speedY = 0;
        pacmanCover.speedX = 0;
        pacmanCover.speedY = 0;
        for (Block ghost : ghosts) {
            ghost.reset();
            char newDirection = getNewRandomDirection(ghost);
            ghost.updateDirection(newDirection);
        }
    }

    public boolean checkCollision(Block a, Block b) {
        Rectangle rectA = new Rectangle(a.x, a.y, a.width, a.height);
        Rectangle rectB = new Rectangle(b.x, b.y, b.width, b.height);
        return rectA.intersects(rectB);
    }

    public boolean checkWallCollision(int nextX, int nextY) {
        Rectangle futurePacman = new Rectangle(nextX, nextY, pacman.width, pacman.height);
        for (Block wall : walls) {
            Rectangle wallRect = new Rectangle(wall.x, wall.y, wall.width, wall.height);
            if (futurePacman.intersects(wallRect)) {
                return true;
            }
        }
        return false;
    }

    public boolean checkGhostCollision(Block currentGhost, int nextX, int nextY) {
        Rectangle futureGhostRect = new Rectangle(nextX, nextY, pacman.width, pacman.height);
        Rectangle currentGhostRect = new Rectangle(currentGhost.x, currentGhost.y, currentGhost.width, currentGhost.height);

        for (Block ghost : ghosts) {
            if (ghost == currentGhost) {
                continue; // Don't check collision with itself 

            }
            Rectangle ghostRect = new Rectangle(ghost.x, ghost.y, ghost.width, ghost.height);
            if (currentGhostRect.intersects(ghostRect)) {
                continue;
            }

            if (futureGhostRect.intersects(ghostRect)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        frameCount++;
        move();
        repaint();
    }

    @Override
    public void keyTyped(KeyEvent e) {
    }

    @Override
    public void keyPressed(KeyEvent e) {
    }

    @Override
    public void keyReleased(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
            reqDirection = 'R';
        } else if (e.getKeyCode() == KeyEvent.VK_LEFT) {
            reqDirection = 'L';
        } else if (e.getKeyCode() == KeyEvent.VK_UP) {
            reqDirection = 'U';
        } else if (e.getKeyCode() == KeyEvent.VK_DOWN) {
            reqDirection = 'D';
        }
    }
}
