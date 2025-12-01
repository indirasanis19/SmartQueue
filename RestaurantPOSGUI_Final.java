import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.EOFException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.List;
import java.util.Arrays;
import java.util.ArrayList;
// Pastikan package 'server' tersedia dan Order.java sudah dicompile
import server.Order;

// Tambahkan import untuk memuat gambar
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

public class RestaurantPOSGUI_Final extends JFrame {

    // --- Variabel Socket ---
    private Socket socket;
    private ObjectOutputStream out;
    private ObjectInputStream objectIn;
    // --- End Socket Variables ---

    private final Color DARK_BG = new Color(30, 31, 37);
    private final Color MEDIUM_BG = new Color(48, 51, 61);
    private final Color TEXT_COLOR = new Color(255, 255, 255);
    private final Color ACCENT_COLOR = new Color(255, 107, 107);
    private final Color INACTIVE_TAB = new Color(133, 137, 153);

    private JTextArea connectionStatusArea;
    private JLabel orderHeaderLabel; // Variabel global untuk header keranjang
    private JTextField dummyNameField = new JTextField("Pelanggan A");

    private static class MenuItem {
        String name;
        double price;
        String stock;
        String imagePath;

        public MenuItem(String name, double price, String stock, String imagePath) {
            this.name = name;
            this.price = price;
            this.stock = stock;
            this.imagePath = imagePath;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o)
                return true;
            if (o == null || getClass() != o.getClass())
                return false;
            MenuItem menuItem = (MenuItem) o;
            return name.equals(menuItem.name);
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }
    }

    // Map untuk Keranjang: Key=MenuItem, Value=Quantity
    private Map<MenuItem, Integer> cartItems = new LinkedHashMap<>();
    private JPanel cartItemsPanel;

    // Daftar item (Menggunakan Arrays.asList untuk kompatibilitas Java 8)
    private final List<MenuItem> menuItems = Arrays.asList(
            new MenuItem("Spicy seasoned seafood noodles", 2.29, "20 Bowls available", "assets/food_1.jpg"),
            new MenuItem("Salted Pasta with mushroom sauce", 2.69, "11 Bowls available", "assets/food_2.jpg"),
            new MenuItem("Beef dumpling in hot and sour soup", 2.99, "16 Bowls available", "assets/food_3.jpg"),
            new MenuItem("Healthy noodle with spinach leaf", 3.29, "22 Bowls available", "assets/food_4.jpg"),
            new MenuItem("Hot spicy fried rice with omelet", 3.49, "13 Bowls available", "assets/food_5.jpg"),
            new MenuItem("Spicy instant noodle with special omelette", 3.59, "17 Bowls available",
                    "assets/food_6.jpg"));

    public RestaurantPOSGUI_Final() {
        setTitle("Jaegar Resto - Client Connected");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        getContentPane().setBackground(DARK_BG);
        setLayout(new BorderLayout());

        connectionStatusArea = new JTextArea(5, 20);
        connectionStatusArea.setEditable(false);
        connectionStatusArea.setBackground(DARK_BG.darker());
        connectionStatusArea.setForeground(TEXT_COLOR);

        add(createHeaderPanel(), BorderLayout.NORTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(800);
        splitPane.setDividerSize(5);
        splitPane.setBackground(DARK_BG);
        splitPane.setOpaque(false);

        splitPane.setLeftComponent(createMenuPanel());

        JPanel cartContainer = createCartPanel();
        splitPane.setRightComponent(cartContainer);

        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.setOpaque(false);
        bottomPanel.add(new JScrollPane(connectionStatusArea), BorderLayout.CENTER);

        JPanel mainContentPanel = new JPanel(new BorderLayout());
        mainContentPanel.setOpaque(false);
        mainContentPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 0, 20));
        mainContentPanel.add(splitPane, BorderLayout.CENTER);
        mainContentPanel.add(bottomPanel, BorderLayout.SOUTH);

        add(mainContentPanel, BorderLayout.CENTER);

        setVisible(true);
        new Thread(() -> setupConnection()).start();
    }

    // =======================================================
    // --- LOGIKA SOCKET DAN THREADING ---
    // =======================================================

    private void setupConnection() {
        SwingUtilities.invokeLater(() -> connectionStatusArea.append("Mencoba koneksi ke server...\n"));
        try {
            socket = new Socket("localhost", 5000);
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            objectIn = new ObjectInputStream(socket.getInputStream());

            // Baca pesan selamat datang dari server
            Object welcome = objectIn.readObject();
            if (welcome instanceof String) {
                SwingUtilities.invokeLater(() -> connectionStatusArea.append("Status: " + (String) welcome + "\n"));
            }

        } catch (Exception e) {
            SwingUtilities.invokeLater(
                    () -> connectionStatusArea.append("Gagal koneksi ke server. Pastikan ServerMain berjalan.\n"));
            e.printStackTrace();
        }
    }

    private void processOrder() {
        if (out == null || socket == null || socket.isClosed()) {
            JOptionPane.showMessageDialog(this, "Koneksi ke server belum siap atau terputus.");
            return;
        }

        if (cartItems.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Keranjang pesanan kosong.");
            return;
        }

        String name = dummyNameField.getText().trim();
        StringBuilder menuSummary = new StringBuilder();

        for (Map.Entry<MenuItem, Integer> entry : cartItems.entrySet()) {
            MenuItem item = entry.getKey();
            int qty = entry.getValue();
            double itemTotal = item.price * qty;

            menuSummary.append(item.name).append(" (x").append(qty).append(", ")
                    .append(String.format("$%.2f", itemTotal)).append("), ");
        }

        String finalMenu = menuSummary.toString().replaceAll(", $", "");

        // Kirim pesanan ke server di thread terpisah (Multithreading)
        new Thread(() -> {
            try {
                // Perintah ke Server: ORDER|Nama|Ringkasan Menu
                out.writeObject("ORDER|" + name + "|" + finalMenu);
                out.flush();

                // Terima respons
                Object response = objectIn.readObject();
                if (response instanceof String) {
                    SwingUtilities.invokeLater(() -> {
                        connectionStatusArea.append("Server Response: " + (String) response + "\n");
                        cartItems.clear();
                        refreshCartPanelDisplay();
                    });
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                SwingUtilities.invokeLater(
                        () -> connectionStatusArea.append("Error saat mengirim pesanan: " + ex.getMessage() + "\n"));
            }
        }).start();
    }

    @SuppressWarnings("unchecked")
    private void lihatAntrian() {
        if (out == null || socket == null || socket.isClosed()) {
            JOptionPane.showMessageDialog(this, "Koneksi ke server belum siap atau terputus.");
            return;
        }

        new Thread(() -> {
            try {
                out.writeObject("LIST");
                out.flush();

                // Terima objek Queue<Order> dari server
                Object obj = objectIn.readObject();
                Queue<Order> orders = (Queue<Order>) obj;

                SwingUtilities.invokeLater(() -> {
                    connectionStatusArea.append("===== Daftar Antrian Terbaru (" + orders.size() + " orders) =====\n");
                    if (orders.isEmpty()) {
                        connectionStatusArea.append("(Kosong)\n");
                    } else {
                        orders.forEach(order -> connectionStatusArea.append(order.toString() + "\n"));
                    }
                    connectionStatusArea.append("\n");
                });
            } catch (EOFException e) {
                SwingUtilities
                        .invokeLater(() -> connectionStatusArea.append("Koneksi server terputus secara tiba-tiba.\n"));
            } catch (Exception e) {
                e.printStackTrace();
                SwingUtilities.invokeLater(
                        () -> connectionStatusArea.append("Error saat melihat antrian: " + e.getMessage() + "\n"));
            }
        }).start();
    }

    private void exitApplication() {
        if (out != null) {
            try {
                out.writeObject("EXIT");
                out.flush();
                socket.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        System.exit(0);
    }

    // =======================================================
    // --- LOGIKA UI MODERN ---
    // =======================================================

    private JPanel createHeaderPanel() {
        JPanel headerPanel = new JPanel(new BorderLayout(10, 0));
        headerPanel.setBackground(DARK_BG);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        JLabel logoLabel = new JLabel("Jaegar Resto");
        logoLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
        logoLabel.setForeground(TEXT_COLOR);

        JLabel dateLabel = new JLabel("Tuesday, 2 Feb 2021");
        dateLabel.setForeground(INACTIVE_TAB);

        JPanel leftHeader = new JPanel(new BorderLayout());
        leftHeader.setOpaque(false);
        leftHeader.add(logoLabel, BorderLayout.NORTH);
        leftHeader.add(dateLabel, BorderLayout.CENTER);

        JTextField searchField = new JTextField("Q Search for food, coffe, etc..");
        searchField.setBackground(MEDIUM_BG);
        searchField.setForeground(INACTIVE_TAB);
        searchField.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        searchField.setPreferredSize(new Dimension(300, 35));

        JPanel centerHeader = new JPanel(new FlowLayout(FlowLayout.LEFT));
        centerHeader.setOpaque(false);
        centerHeader.add(searchField);

        headerPanel.add(leftHeader, BorderLayout.WEST);
        headerPanel.add(centerHeader, BorderLayout.CENTER);

        headerPanel.add(new JSeparator(SwingConstants.HORIZONTAL) {
            {
                setForeground(MEDIUM_BG);
            }
        }, BorderLayout.SOUTH);

        return headerPanel;
    }

    private JPanel createMenuPanel() {
        JPanel menuContainer = new JPanel(new BorderLayout());
        menuContainer.setBackground(DARK_BG);

        JPanel categoryPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 20, 10));
        categoryPanel.setBackground(DARK_BG);

        String[] categories = { "Hot Dishes", "Cold Dishes", "Soup", "Grill", "Appetizer", "Dessert" };
        for (String cat : categories) {
            JButton catBtn = createStyledButton(cat, DARK_BG, INACTIVE_TAB);
            if (cat.equals("Hot Dishes")) {
                catBtn.setForeground(ACCENT_COLOR);
                catBtn.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, ACCENT_COLOR));
            }
            categoryPanel.add(catBtn);
        }

        JPanel topMenuControl = new JPanel(new BorderLayout());
        topMenuControl.setOpaque(false);
        topMenuControl.add(new JLabel("Choose Dishes") {
            {
                setFont(new Font("SansSerif", Font.BOLD, 18));
                setForeground(TEXT_COLOR);
                setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
            }
        }, BorderLayout.WEST);

        JComboBox<String> sort = new JComboBox<>(new String[] { "Dine In", "Take Away" });
        sort.setBackground(MEDIUM_BG);
        sort.setForeground(TEXT_COLOR);
        JPanel sortWrapper = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        sortWrapper.setOpaque(false);
        sortWrapper.add(sort);
        topMenuControl.add(sortWrapper, BorderLayout.EAST);

        menuContainer.add(categoryPanel, BorderLayout.NORTH);

        JPanel menuListPanel = new JPanel(new GridLayout(0, 3, 30, 30));
        menuListPanel.setBackground(DARK_BG);
        menuListPanel.setBorder(BorderFactory.createEmptyBorder(20, 0, 0, 0));

        for (MenuItem item : menuItems) {
            menuListPanel.add(createMenuItemCard(item));
        }

        JScrollPane scrollPane = new JScrollPane(menuListPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getViewport().setBackground(DARK_BG);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        JPanel contentWrapper = new JPanel(new BorderLayout());
        contentWrapper.setOpaque(false);
        contentWrapper.add(topMenuControl, BorderLayout.NORTH);
        contentWrapper.add(scrollPane, BorderLayout.CENTER);

        menuContainer.add(contentWrapper, BorderLayout.CENTER);

        return menuContainer;
    }

    private JPanel createMenuItemCard(MenuItem item) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(MEDIUM_BG);
        card.setBorder(BorderFactory.createEmptyBorder(5, 5, 15, 5));
        card.setPreferredSize(new Dimension(200, 250));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel imageLabel = new JLabel() {
            {
                setPreferredSize(new Dimension(180, 120));
                setOpaque(true);
                setBackground(DARK_BG.brighter());
                setHorizontalAlignment(SwingConstants.CENTER);
                setForeground(TEXT_COLOR);

                // --- Logika memuat gambar ---
                try {
                    // Pastikan folder 'assets' ada di root project
                    File imageFile = new File(item.imagePath);
                    if (imageFile.exists()) {
                        Image img = ImageIO.read(imageFile).getScaledInstance(180, 120, Image.SCALE_SMOOTH);
                        setIcon(new ImageIcon(img));
                        setText(null);
                    } else {
                        setText("[Image Not Found: " + item.imagePath + "]");
                    }
                } catch (IOException e) {
                    setText("[Error Loading Image: " + item.name + "]");
                }
                // --- End Logika memuat gambar ---
            }
        };

        JPanel imageWrapper = new JPanel(new FlowLayout(FlowLayout.CENTER));
        imageWrapper.setOpaque(false);
        imageWrapper.add(imageLabel);

        JLabel nameLabel = new JLabel(item.name);
        nameLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        nameLabel.setForeground(TEXT_COLOR);
        nameLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel priceLabel = new JLabel("$" + String.format("%.2f", item.price));
        priceLabel.setForeground(TEXT_COLOR);
        priceLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel stockLabel = new JLabel(item.stock);
        stockLabel.setForeground(INACTIVE_TAB);
        stockLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        stockLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        card.add(imageWrapper);
        card.add(Box.createVerticalStrut(5));
        card.add(nameLabel);
        card.add(Box.createVerticalStrut(5));
        card.add(priceLabel);
        card.add(stockLabel);

        // Event listener untuk menambahkan ke keranjang (QTY +1)
        card.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                // Tambahkan atau tingkatkan kuantitas
                cartItems.put(item, cartItems.getOrDefault(item, 0) + 1);
                refreshCartPanelDisplay();
            }
        });

        return card;
    }

    private JPanel createCartPanel() {
        JPanel cartContainer = new JPanel(new BorderLayout());
        cartContainer.setBackground(MEDIUM_BG);
        cartContainer.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // INISIALISASI VARIABEL GLOBAL orderHeaderLabel
        orderHeaderLabel = new JLabel("Orders #34562");
        orderHeaderLabel.setFont(new Font("SansSerif", Font.BOLD, 20));
        orderHeaderLabel.setForeground(TEXT_COLOR);

        JPanel cartNav = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        cartNav.setBackground(MEDIUM_BG);
        JButton dineInBtn = createStyledButton("Dine In", ACCENT_COLOR, TEXT_COLOR);
        JButton toGoBtn = createStyledButton("To Go", MEDIUM_BG.brighter(), INACTIVE_TAB);
        JButton deliveryBtn = createStyledButton("Delivery", MEDIUM_BG.brighter(), INACTIVE_TAB);
        cartNav.add(dineInBtn);
        cartNav.add(toGoBtn);
        cartNav.add(deliveryBtn);

        JPanel topCart = new JPanel(new GridLayout(2, 1));
        topCart.setOpaque(false);
        topCart.add(orderHeaderLabel);
        topCart.add(cartNav);

        cartItemsPanel = new JPanel();
        cartItemsPanel.setLayout(new BoxLayout(cartItemsPanel, BoxLayout.Y_AXIS));
        cartItemsPanel.setOpaque(false);

        JScrollPane itemScrollPane = new JScrollPane(cartItemsPanel);
        itemScrollPane.setBorder(BorderFactory.createEmptyBorder());
        itemScrollPane.getViewport().setBackground(MEDIUM_BG);
        itemScrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        JPanel footerPanel = createCartFooter();

        cartContainer.add(topCart, BorderLayout.NORTH);
        cartContainer.add(itemScrollPane, BorderLayout.CENTER);

        // Tombol Lihat Antrian dan Exit
        JButton listQueueBtn = createStyledButton("Lihat Antrian Server", MEDIUM_BG.brighter(), Color.BLACK);
        listQueueBtn.addActionListener(e -> lihatAntrian());

        JButton exitBtn = createStyledButton("Exit", ACCENT_COLOR.darker(), Color.BLACK);
        exitBtn.addActionListener(e -> exitApplication());

        JPanel debugPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        debugPanel.setOpaque(false);
        debugPanel.add(listQueueBtn);
        debugPanel.add(Box.createHorizontalStrut(10));
        debugPanel.add(exitBtn);

        // Tambahkan dummyNameField di atas footer (jika ingin tetap terlihat)
        JPanel bottomControl = new JPanel(new BorderLayout(0, 5));
        bottomControl.setOpaque(false);
        bottomControl.add(dummyNameField, BorderLayout.NORTH);
        bottomControl.add(debugPanel, BorderLayout.SOUTH);

        // Ganti footer dengan container baru yang menampung summary, payment, dan
        // bottomControl
        JPanel finalSouthPanel = new JPanel(new BorderLayout(0, 10));
        finalSouthPanel.setOpaque(false);
        finalSouthPanel.add(footerPanel, BorderLayout.NORTH);
        finalSouthPanel.add(bottomControl, BorderLayout.SOUTH);

        cartContainer.remove(footerPanel); // Hapus footer lama (jika sudah ditambahkan sebelumnya)
        cartContainer.add(finalSouthPanel, BorderLayout.SOUTH);

        refreshCartPanelDisplay();

        return cartContainer;
    }

    private JPanel createCartFooter() {
        JPanel footerPanel = new JPanel(new BorderLayout(0, 10));
        footerPanel.setName("CartFooter");
        footerPanel.setOpaque(false);
        footerPanel.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));

        JPanel summaryPanel = new JPanel(new GridLayout(2, 2, 0, 5));
        summaryPanel.setOpaque(false);
        summaryPanel.add(new JLabel("Discount") {
            {
                setForeground(INACTIVE_TAB);
            }
        });
        summaryPanel.add(new JLabel("$0") {
            {
                setHorizontalAlignment(SwingConstants.RIGHT);
                setForeground(TEXT_COLOR);
            }
        });
        summaryPanel.add(new JLabel("Sub total") {
            {
                setForeground(INACTIVE_TAB);
            }
        });
        summaryPanel.add(new JLabel(String.format("$%.2f", calculateCartTotal())) {
            {
                setName("TotalLabel");
                setHorizontalAlignment(SwingConstants.RIGHT);
                setForeground(TEXT_COLOR);
                setFont(getFont().deriveFont(Font.BOLD));
            }
        });

        // MODIFIKASI: Mengubah TEXT_COLOR menjadi Color.BLACK
        JButton paymentBtn = createStyledButton("Continue to Payment", ACCENT_COLOR, Color.BLACK);
        paymentBtn.setFont(new Font("SansSerif", Font.BOLD, 16));
        paymentBtn.setPreferredSize(new Dimension(300, 50));
        paymentBtn.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));

        paymentBtn.addActionListener(e -> processOrder());

        footerPanel.add(summaryPanel, BorderLayout.NORTH);
        footerPanel.add(paymentBtn, BorderLayout.CENTER);

        return footerPanel;
    }

    private double calculateCartTotal() {
        double total = 0;
        for (Map.Entry<MenuItem, Integer> entry : cartItems.entrySet()) {
            total += entry.getKey().price * entry.getValue();
        }
        return total;
    }

    private void updateCartTotalInFooter() {
        double total = calculateCartTotal();

        // Menggunakan nama komponen untuk update
        findAndProcessComponent(this.getContentPane(), "TotalLabel", comp -> {
            if (comp instanceof JLabel) {
                ((JLabel) comp).setText(String.format("$%.2f", total));
            }
        });

        // Update header order
        orderHeaderLabel.setText("Orders #34562 (Items: " + cartItems.size() + ")");
    }

    // Utilitas untuk mencari komponen berdasarkan nama (mengganti getConstraints
    // yang error)
    private void findAndProcessComponent(Container container, String name,
            java.util.function.Consumer<Component> consumer) {
        for (Component comp : container.getComponents()) {
            if (name.equals(comp.getName())) {
                consumer.accept(comp);
            }
            if (comp instanceof Container) {
                findAndProcessComponent((Container) comp, name, consumer);
            }
        }
    }

    private void refreshCartPanelDisplay() {
        cartItemsPanel.removeAll();

        // Header Kolom
        JPanel header = new JPanel(new GridLayout(1, 4, 10, 0));
        header.setOpaque(false);
        header.add(new JLabel("Item") {
            {
                setForeground(INACTIVE_TAB);
            }
        });
        header.add(new JLabel("Qty") {
            {
                setForeground(INACTIVE_TAB);
                setHorizontalAlignment(SwingConstants.CENTER);
            }
        });
        header.add(new JLabel("Price") {
            {
                setForeground(INACTIVE_TAB);
                setHorizontalAlignment(SwingConstants.RIGHT);
            }
        });
        header.add(new JLabel("Del") {
            {
                setForeground(INACTIVE_TAB);
                setHorizontalAlignment(SwingConstants.CENTER);
            }
        });

        cartItemsPanel.add(header);
        cartItemsPanel.add(new JSeparator() {
            {
                setForeground(DARK_BG.brighter());
            }
        });

        for (Map.Entry<MenuItem, Integer> entry : cartItems.entrySet()) {
            cartItemsPanel.add(createCartItem(entry.getKey(), entry.getValue()));
        }

        updateCartTotalInFooter();

        cartItemsPanel.revalidate();
        cartItemsPanel.repaint();
    }

    private JPanel createCartItem(MenuItem item, int qty) {
        JPanel itemPanel = new JPanel(new GridLayout(1, 4, 10, 0));
        itemPanel.setOpaque(false);
        itemPanel.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));

        // 1. Item Name
        JLabel nameLabel = new JLabel(item.name);
        nameLabel.setForeground(TEXT_COLOR);

        JPanel nameWrapper = new JPanel(new BorderLayout());
        nameWrapper.setOpaque(false);
        nameWrapper.add(nameLabel, BorderLayout.NORTH);

        // 2. Quantity Control
        JPanel qtyControl = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
        qtyControl.setOpaque(false);

        JButton minusBtn = createStyledButton("-", MEDIUM_BG.brighter(), TEXT_COLOR);
        minusBtn.setPreferredSize(new Dimension(30, 30));
        minusBtn.setBorder(BorderFactory.createLineBorder(ACCENT_COLOR));
        minusBtn.addActionListener(e -> {
            int currentQty = cartItems.getOrDefault(item, 0);
            if (currentQty > 1) {
                cartItems.put(item, currentQty - 1);
            } else {
                cartItems.remove(item);
            }
            refreshCartPanelDisplay();
        });

        JTextField qtyField = new JTextField(String.valueOf(qty));
        qtyField.setPreferredSize(new Dimension(30, 30));
        qtyField.setHorizontalAlignment(SwingConstants.CENTER);
        qtyField.setBackground(ACCENT_COLOR);
        qtyField.setForeground(TEXT_COLOR);
        qtyField.setEditable(false);

        JButton plusBtn = createStyledButton("+", MEDIUM_BG.brighter(), Color.BLACK;
        plusBtn.setPreferredSize(new Dimension(30, 30));
        plusBtn.setBorder(BorderFactory.createLineBorder(ACCENT_COLOR));
        plusBtn.addActionListener(e -> {
            cartItems.put(item, cartItems.getOrDefault(item, 0) + 1);
            refreshCartPanelDisplay();
        });

        qtyControl.add(minusBtn);
        qtyControl.add(qtyField);
        qtyControl.add(plusBtn);

        // 3. Total Price
        JLabel totalLabel = new JLabel("$" + String.format("%.2f", item.price * qty));
        totalLabel.setForeground(TEXT_COLOR);
        totalLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        // 4. Delete button (Hapus total)
        JButton deleteBtn = createStyledButton("🗑️", MEDIUM_BG.brighter(), Color.BLACK);
        deleteBtn.setPreferredSize(new Dimension(30, 30));
        deleteBtn.addActionListener(e -> {
            cartItems.remove(item);
            refreshCartPanelDisplay();
        });

        JPanel deleteWrapper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        deleteWrapper.setOpaque(false);
        deleteWrapper.add(deleteBtn);

        // Placement ke itemPanel
        itemPanel.add(nameWrapper);
        itemPanel.add(qtyControl);
        itemPanel.add(totalLabel);
        itemPanel.add(deleteWrapper);

        return itemPanel;
    }

    private JButton createStyledButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));
        return btn;
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Fallback
        }

        SwingUtilities.invokeLater(() -> {
            new RestaurantPOSGUI_Final().setVisible(true);
        });
    }
}