package com.group18.travel;

import java.awt.*;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
//import java.util.List;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

import com.group18.travel.TravelService.IdName;

public class TravelReservationApp extends JFrame {
    private static final String[] FLIGHT_TYPES = {"DOMESTIC", "INTERNATIONAL"};
    private static final String[] TICKET_TYPES = {"ONE_WAY", "ROUND_TRIP"};
    private static final String[] CLASSES      = {"ECONOMY", "BUSINESS", "FIRST"};
    private static final String[] MEALS        = {"NONE", "VEGETARIAN", "VEGAN", "KOSHER", "HALAL", "GLUTEN_FREE"};

    private final TravelService service = new TravelService();
    private final Session session;
    private final JTable outputTable = new JTable();
    private final JTextArea statusArea = new JTextArea(5, 80);

    // Tracks the most recently created ticket on the customer/rep tab so subsequent segments (eg round-trip) can be added under the same ticket_no.
    private String currentTicketNo = null;

    public TravelReservationApp(Session session) {
        super("Online Travel Reservation System");
        this.session = session;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1500, 950);
        setMinimumSize(new Dimension(1250, 760));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));

        // Top barr
        add(buildTopBar(), BorderLayout.NORTH);

        // Center: role-specific content. (fixed bugs)
        JTabbedPane main;
        switch (session.getRole()) {
            case CUSTOMER:     main = buildCustomerView();  break;
            case CUSTOMER_REP: main = buildRepView();       break;
            case ADMIN:        main = buildAdminView();     break;
            default: throw new IllegalStateException("Unknown role: " + session.getRole());
        }

        outputTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        outputTable.setRowSorter(new TableRowSorter<>(outputTable.getModel()));
        JScrollPane tableScroll = new JScrollPane(outputTable);
        tableScroll.setBorder(BorderFactory.createTitledBorder("Results (click column headers to sort)"));

        statusArea.setEditable(false);
        statusArea.setLineWrap(true);
        statusArea.setWrapStyleWord(true);
        JScrollPane statusScroll = new JScrollPane(statusArea);
        statusScroll.setBorder(BorderFactory.createTitledBorder("Status"));
        statusScroll.setPreferredSize(new Dimension(1500, 130));

        JSplitPane bottomSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, statusScroll);
        bottomSplit.setResizeWeight(0.85);
        bottomSplit.setDividerLocation(560);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, main, bottomSplit);
        mainSplit.setResizeWeight(0.4);
        mainSplit.setDividerLocation(360);

        add(mainSplit, BorderLayout.CENTER);
    }

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(new EmptyBorder(8, 12, 8, 12));
        bar.setBackground(new Color(245, 247, 250));
        JLabel info = new JLabel("Logged in as: " + session.getDisplayName() +
                "  ·  Role: " + session.getRole() +
                "  ·  ID: " + session.getUserId());
        info.setFont(info.getFont().deriveFont(Font.BOLD));
        bar.add(info, BorderLayout.WEST);

        JButton logout = new JButton("Logout");
        logout.addActionListener(e -> {
            dispose();
            new LoginFrame().setVisible(true);
        });
        bar.add(logout, BorderLayout.EAST);
        return bar;
    }

    private JScrollPane wrap(JPanel content) {
        JScrollPane scroll = new JScrollPane(content,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setBorder(null);
        return scroll;
    }

    private JPanel section(String title) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title),
                new EmptyBorder(6, 6, 6, 6)));
        return p;
    }

    private JPanel column() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(new EmptyBorder(10, 10, 10, 10));
        return p;
    }

    // customer view
    private JTabbedPane buildCustomerView() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Search & Reserve", wrap(buildCustomerSearchReserve()));
        tabs.addTab("My Reservations",  wrap(buildCustomerHistory()));
        tabs.addTab("Q&A",              wrap(buildCustomerQA()));
        tabs.addTab("Notifications",    wrap(buildCustomerNotifications()));
        return tabs;
    }

    private JPanel buildCustomerSearchReserve() {
        JPanel root = column();

        // search
        JPanel search = section("Search Flights");
        JComboBox<IdName> fromCombo = comboAirports();
        JComboBox<IdName> toCombo   = comboAirports();
        JTextField depDate = new JTextField(LocalDate.now().toString(), 10);
        JTextField retDate = new JTextField(LocalDate.now().plusDays(7).toString(), 10);
        JTextField time    = new JTextField("08:00:00", 8);
        JCheckBox flexible = new JCheckBox("Flexible (\u00B13 days)");
        JButton directBtn   = new JButton("Direct");
        JButton indirectBtn = new JButton("1-Stop");
        JButton roundBtn    = new JButton("Round-Trip");

        search.add(new JLabel("From:"));   search.add(fromCombo);
        search.add(new JLabel("To:"));     search.add(toCombo);
        search.add(new JLabel("Depart:")); search.add(depDate);
        search.add(new JLabel("Return:")); search.add(retDate);
        search.add(new JLabel("Approx Time:")); search.add(time);
        search.add(flexible);
        search.add(directBtn); search.add(indirectBtn); search.add(roundBtn);

        directBtn.addActionListener(e -> runTable(() -> {
            Date d = Date.valueOf(depDate.getText().trim());
            Date[] range = flexible.isSelected() ? flex(d) : exact(d);
            return service.searchDirectFlights(idOf(fromCombo), idOf(toCombo),
                    range[0], range[1], Time.valueOf(time.getText().trim()));
        }));
        indirectBtn.addActionListener(e -> runTable(() -> {
            Date d = Date.valueOf(depDate.getText().trim());
            Date[] range = flexible.isSelected() ? flex(d) : exact(d);
            return service.searchIndirectFlights(idOf(fromCombo), idOf(toCombo),
                    range[0], range[1], Time.valueOf(time.getText().trim()));
        }));
        roundBtn.addActionListener(e -> runTable(() -> {
            Date d = Date.valueOf(depDate.getText().trim());
            Date r = Date.valueOf(retDate.getText().trim());
            Date[] dr = flexible.isSelected() ? flex(d) : exact(d);
            Date[] rr = flexible.isSelected() ? flex(r) : exact(r);
            return service.searchRoundTrip(idOf(fromCombo), idOf(toCombo),
                    dr[0], dr[1], rr[0], rr[1], Time.valueOf(time.getText().trim()));
        }));

        // filter
        JPanel filter = section("Filter Results");
        JComboBox<IdName> airlineFilter = comboAirlinesWithAny();
        JTextField maxPrice = new JTextField(6);
        JTextField depFrom = new JTextField(8);
        JTextField depTo   = new JTextField(8);
        JTextField arrFrom = new JTextField(8);
        JTextField arrTo   = new JTextField(8);
        JButton applyFilter = new JButton("Apply Filter");
        JButton clearFilter = new JButton("Clear");
        filter.add(new JLabel("Airline:"));     filter.add(airlineFilter);
        filter.add(new JLabel("Max Price:"));   filter.add(maxPrice);
        filter.add(new JLabel("Depart \u2265"));  filter.add(depFrom);
        filter.add(new JLabel("Depart \u2264"));  filter.add(depTo);
        filter.add(new JLabel("Arrive \u2265"));  filter.add(arrFrom);
        filter.add(new JLabel("Arrive \u2264"));  filter.add(arrTo);
        filter.add(applyFilter); filter.add(clearFilter);

        applyFilter.addActionListener(e -> applyResultFilter(
                idOf(airlineFilter),
                maxPrice.getText().trim(),
                depFrom.getText().trim(), depTo.getText().trim(),
                arrFrom.getText().trim(), arrTo.getText().trim()));
        clearFilter.addActionListener(e -> clearResultFilter());

        // reverse
        JPanel reserve = section("Reserve / Buy Selected Flight");
        JLabel ticketLabel = new JLabel("(no current ticket)");
        JButton newTicketBtn = new JButton("Start New Ticket");
        JComboBox<String> ticketTypeCombo = new JComboBox<>(TICKET_TYPES);
        JCheckBox flexFlag = new JCheckBox("Flexible Dates Ticket");
        JTextField fareField = new JTextField("0.00", 6);
        JTextField feeField  = new JTextField("25.00", 5);
        JTextField seatField = new JTextField("12A", 4);
        JComboBox<String> classCombo = new JComboBox<>(CLASSES);
        JComboBox<String> mealCombo  = new JComboBox<>(MEALS);
        JButton reserveBtn  = new JButton("Reserve Selected Row");
        JButton addSegBtn   = new JButton("Add Selected as Next Segment");
        JButton waitlistBtn = new JButton("Join Waitlist for Selected");

        reserve.add(new JLabel("Current ticket:")); reserve.add(ticketLabel); reserve.add(newTicketBtn);
        reserve.add(new JLabel("Type:"));  reserve.add(ticketTypeCombo); reserve.add(flexFlag);
        reserve.add(new JLabel("Fare:"));  reserve.add(fareField);
        reserve.add(new JLabel("Fee:"));   reserve.add(feeField);
        reserve.add(new JLabel("Seat:"));  reserve.add(seatField);
        reserve.add(new JLabel("Class:")); reserve.add(classCombo);
        reserve.add(new JLabel("Meal:"));  reserve.add(mealCombo);
        reserve.add(reserveBtn); reserve.add(addSegBtn); reserve.add(waitlistBtn);

        newTicketBtn.addActionListener(e -> {
            currentTicketNo = null;
            ticketLabel.setText("(no current ticket)");
            log("Started new ticket. Reserve a flight to create it.");
        });

        reserveBtn.addActionListener(e -> runAction(() -> {
            String[] flight = pickFlightFromSelection();
            if (flight == null) throw new IllegalStateException("Select a flight row from the Results table first.");
            if (service.isFlightFull(flight[0], flight[1], Date.valueOf(flight[2]))) {
                throw new IllegalStateException("Flight is full. Use 'Join Waitlist' instead.");
            }
            String tno = service.generateTicketNo();
            service.createTicket(tno,
                    (String) ticketTypeCombo.getSelectedItem(),
                    parseDouble(fareField.getText()),
                    parseDouble(feeField.getText()),
                    flexFlag.isSelected(),
                    session.getUserId());
            service.addTicketSegment(tno, 1,
                    seatField.getText().trim(),
                    (String) mealCombo.getSelectedItem(),
                    (String) classCombo.getSelectedItem(),
                    flight[0], flight[1], Date.valueOf(flight[2]));
            currentTicketNo = tno;
            ticketLabel.setText(tno);
            log("Reservation created. Ticket: " + tno + " (segment 1: " + flight[0] + flight[1] + " " + flight[2] + ")");
        }));

        addSegBtn.addActionListener(e -> runAction(() -> {
            if (currentTicketNo == null) throw new IllegalStateException("No current ticket. Click 'Reserve Selected Row' first.");
            String[] flight = pickFlightFromSelection();
            if (flight == null) throw new IllegalStateException("Select a flight row first.");
            if (service.isFlightFull(flight[0], flight[1], Date.valueOf(flight[2]))) {
                throw new IllegalStateException("That flight is full.");
            }
            int next = service.getNextSegmentNo(currentTicketNo);
            service.addTicketSegment(currentTicketNo, next,
                    seatField.getText().trim(),
                    (String) mealCombo.getSelectedItem(),
                    (String) classCombo.getSelectedItem(),
                    flight[0], flight[1], Date.valueOf(flight[2]));
            log("Added segment " + next + " to ticket " + currentTicketNo + ".");
        }));

        waitlistBtn.addActionListener(e -> runAction(() -> {
            String[] flight = pickFlightFromSelection();
            if (flight == null) throw new IllegalStateException("Select a flight row first.");
            service.addToWaitlist(session.getUserId(), flight[0], flight[1], Date.valueOf(flight[2]));
            log("Added to waitlist for " + flight[0] + flight[1] + " on " + flight[2] + ".");
        }));

        root.add(search);
        root.add(Box.createVerticalStrut(6));
        root.add(filter);
        root.add(Box.createVerticalStrut(6));
        root.add(reserve);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildCustomerHistory() {
        JPanel root = column();

        JPanel hist = section("My Reservations");
        JButton pastBtn = new JButton("Past Reservations");
        JButton upBtn   = new JButton("Upcoming Reservations");
        hist.add(pastBtn); hist.add(upBtn);
        pastBtn.addActionListener(e -> runTable(() -> service.reservationsForCustomer(session.getUserId(), false)));
        upBtn.addActionListener(e -> runTable(() -> service.reservationsForCustomer(session.getUserId(), true)));

        JPanel cancel = section("Cancel a Reservation (business / first only)");
        JTextField ticketField = new JTextField(14);
        JButton cancelBtn = new JButton("Cancel Ticket");
        cancel.add(new JLabel("Ticket #:")); cancel.add(ticketField); cancel.add(cancelBtn);
        cancelBtn.addActionListener(e -> runAction(() -> {
            int n = service.cancelTicketIfAllowed(ticketField.getText().trim());
            if (n == 0) log("Nothing was cancelled. Ticket may not be eligible (economy tickets cannot be cancelled).");
            else log(n + " segment(s) cancelled. Any waitlisted customers were notified.");
        }));

        root.add(hist); root.add(Box.createVerticalStrut(6)); root.add(cancel);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildCustomerQA() {
        JPanel root = column();

        JPanel post = section("Post a Question to Customer Rep");
        JTextField subject = new JTextField(28);
        JTextField body    = new JTextField(40);
        JButton postBtn = new JButton("Post Question");
        post.add(new JLabel("Subject:")); post.add(subject);
        post.add(new JLabel("Body:"));    post.add(body);
        post.add(postBtn);
        postBtn.addActionListener(e -> runAction(() -> {
            if (subject.getText().trim().isEmpty() || body.getText().trim().isEmpty())
                throw new IllegalStateException("Both subject and body are required.");
            service.postQuestion(service.generateQuestionId(),
                    session.getUserId(),
                    subject.getText().trim(),
                    body.getText().trim());
            subject.setText(""); body.setText("");
            log("Question posted. A customer rep will reply soon.");
        }));

        JPanel mine = section("My Questions");
        JButton myBtn = new JButton("View My Questions");
        mine.add(myBtn);
        myBtn.addActionListener(e -> runTable(() -> service.myQuestions(session.getUserId())));

        JPanel browse = section("Browse / Search Q&A");
        JTextField keyword = new JTextField(20);
        JButton browseBtn = new JButton("Browse / Search");
        browse.add(new JLabel("Keyword (blank = all):")); browse.add(keyword); browse.add(browseBtn);
        browseBtn.addActionListener(e -> runTable(() -> service.searchAnsweredQuestions(keyword.getText().trim())));

        root.add(post); root.add(Box.createVerticalStrut(6));
        root.add(mine); root.add(Box.createVerticalStrut(6));
        root.add(browse);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildCustomerNotifications() {
        JPanel root = column();
        JPanel p = section("Notifications");
        JButton refresh   = new JButton("Refresh");
        JButton markRead  = new JButton("Mark All Read");
        p.add(refresh); p.add(markRead);
        refresh.addActionListener(e -> runTable(() -> service.notificationsForCustomer(session.getUserId())));
        markRead.addActionListener(e -> runAction(() -> {
            service.markNotificationsRead(session.getUserId());
            log("All notifications marked read.");
        }));
        root.add(p);
        root.add(Box.createVerticalGlue());
        return root;
    }

    // customer rep view
    private JTabbedPane buildRepView() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Reservations",  wrap(buildRepReservations()));
        tabs.addTab("Manage Data",   wrap(buildRepManageData()));
        tabs.addTab("Waitlist & Airport Flights", wrap(buildRepLookups()));
        tabs.addTab("Answer Q&A",    wrap(buildRepQA()));
        return tabs;
    }

    private JPanel buildRepReservations() {
        JPanel root = column();

        // Search (same panel design as customer)
        JPanel search = section("Search Flights for Customer");
        JComboBox<IdName> fromCombo = comboAirports();
        JComboBox<IdName> toCombo   = comboAirports();
        JTextField depDate = new JTextField(LocalDate.now().toString(), 10);
        JTextField time    = new JTextField("08:00:00", 8);
        JCheckBox flexible = new JCheckBox("Flexible \u00B13d");
        JButton directBtn   = new JButton("Direct");
        JButton indirectBtn = new JButton("1-Stop");
        search.add(new JLabel("From:"));   search.add(fromCombo);
        search.add(new JLabel("To:"));     search.add(toCombo);
        search.add(new JLabel("Date:"));   search.add(depDate);
        search.add(new JLabel("Time:"));   search.add(time);
        search.add(flexible);
        search.add(directBtn); search.add(indirectBtn);

        directBtn.addActionListener(e -> runTable(() -> {
            Date d = Date.valueOf(depDate.getText().trim());
            Date[] range = flexible.isSelected() ? flex(d) : exact(d);
            return service.searchDirectFlights(idOf(fromCombo), idOf(toCombo),
                    range[0], range[1], Time.valueOf(time.getText().trim()));
        }));
        indirectBtn.addActionListener(e -> runTable(() -> {
            Date d = Date.valueOf(depDate.getText().trim());
            Date[] range = flexible.isSelected() ? flex(d) : exact(d);
            return service.searchIndirectFlights(idOf(fromCombo), idOf(toCombo),
                    range[0], range[1], Time.valueOf(time.getText().trim()));
        }));

        // Make reservation on behalf of customer
        JPanel reserve = section("Make Reservation on Behalf of Customer");
        JComboBox<IdName> custCombo = comboCustomers();
        JLabel ticketLabel = new JLabel("(no current ticket)");
        JButton newTicketBtn = new JButton("Start New Ticket");
        JComboBox<String> ticketTypeCombo = new JComboBox<>(TICKET_TYPES);
        JCheckBox flexFlag = new JCheckBox("Flexible");
        JTextField fareField = new JTextField("0.00", 6);
        JTextField feeField  = new JTextField("25.00", 5);
        JTextField seatField = new JTextField("12A", 4);
        JComboBox<String> classCombo = new JComboBox<>(CLASSES);
        JComboBox<String> mealCombo  = new JComboBox<>(MEALS);
        JButton reserveBtn = new JButton("Reserve Selected Row");
        JButton addSegBtn  = new JButton("Add as Next Segment");

        reserve.add(new JLabel("Customer:")); reserve.add(custCombo);
        reserve.add(new JLabel("Current ticket:")); reserve.add(ticketLabel); reserve.add(newTicketBtn);
        reserve.add(new JLabel("Type:")); reserve.add(ticketTypeCombo); reserve.add(flexFlag);
        reserve.add(new JLabel("Fare:")); reserve.add(fareField);
        reserve.add(new JLabel("Fee:"));  reserve.add(feeField);
        reserve.add(new JLabel("Seat:")); reserve.add(seatField);
        reserve.add(new JLabel("Class:"));reserve.add(classCombo);
        reserve.add(new JLabel("Meal:")); reserve.add(mealCombo);
        reserve.add(reserveBtn); reserve.add(addSegBtn);

        newTicketBtn.addActionListener(e -> {
            currentTicketNo = null;
            ticketLabel.setText("(no current ticket)");
        });
        reserveBtn.addActionListener(e -> runAction(() -> {
            String customerId = idOf(custCombo);
            if (customerId == null) throw new IllegalStateException("Pick a customer first.");
            String[] flight = pickFlightFromSelection();
            if (flight == null) throw new IllegalStateException("Select a flight row from Results.");
            String tno = service.generateTicketNo();
            service.createTicket(tno,
                    (String) ticketTypeCombo.getSelectedItem(),
                    parseDouble(fareField.getText()),
                    parseDouble(feeField.getText()),
                    flexFlag.isSelected(), customerId);
            service.addTicketSegment(tno, 1, seatField.getText().trim(),
                    (String) mealCombo.getSelectedItem(),
                    (String) classCombo.getSelectedItem(),
                    flight[0], flight[1], Date.valueOf(flight[2]));
            currentTicketNo = tno;
            ticketLabel.setText(tno);
            log("Reserved ticket " + tno + " for customer " + customerId + ".");
        }));
        addSegBtn.addActionListener(e -> runAction(() -> {
            if (currentTicketNo == null) throw new IllegalStateException("No current ticket.");
            String[] flight = pickFlightFromSelection();
            if (flight == null) throw new IllegalStateException("Select a flight row first.");
            int next = service.getNextSegmentNo(currentTicketNo);
            service.addTicketSegment(currentTicketNo, next,
                    seatField.getText().trim(),
                    (String) mealCombo.getSelectedItem(),
                    (String) classCombo.getSelectedItem(),
                    flight[0], flight[1], Date.valueOf(flight[2]));
            log("Added segment " + next + " to ticket " + currentTicketNo + ".");
        }));

        // Edit existing reservation
        JPanel edit = section("Edit Reservation Segment");
        JTextField eTicket = new JTextField(14);
        JTextField eSeg    = new JTextField("1", 3);
        JTextField eSeat   = new JTextField(4);
        JComboBox<String> eClass = new JComboBox<>(CLASSES);
        JComboBox<String> eMeal  = new JComboBox<>(MEALS);
        JButton editBtn = new JButton("Update Segment");
        edit.add(new JLabel("Ticket #:")); edit.add(eTicket);
        edit.add(new JLabel("Seg #:"));    edit.add(eSeg);
        edit.add(new JLabel("Seat:"));     edit.add(eSeat);
        edit.add(new JLabel("Class:"));    edit.add(eClass);
        edit.add(new JLabel("Meal:"));     edit.add(eMeal);
        edit.add(editBtn);
        editBtn.addActionListener(e -> runAction(() -> {
            service.updateTicketSegment(eTicket.getText().trim(), Integer.parseInt(eSeg.getText().trim()),
                    eSeat.getText().trim(),
                    (String) eMeal.getSelectedItem(),
                    (String) eClass.getSelectedItem());
            log("Segment updated.");
        }));

        // Cancel reservation on behalf of customer
        JPanel cancel = section("Cancel Reservation");
        JTextField cTicket = new JTextField(14);
        JButton cancelBtn = new JButton("Cancel (business/first only)");
        cancel.add(new JLabel("Ticket #:")); cancel.add(cTicket); cancel.add(cancelBtn);
        cancelBtn.addActionListener(e -> runAction(() -> {
            int n = service.cancelTicketIfAllowed(cTicket.getText().trim());
            log(n == 0 ? "Nothing cancelled (economy tickets cannot be cancelled)." :
                         n + " segment(s) cancelled. Waitlist notified.");
        }));

        root.add(search); root.add(Box.createVerticalStrut(6));
        root.add(reserve); root.add(Box.createVerticalStrut(6));
        root.add(edit);   root.add(Box.createVerticalStrut(6));
        root.add(cancel);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildRepManageData() {
        JPanel root = column();

        // Airports
        JPanel ap = section("Manage Airports");
        JTextField apId = new JTextField(3), apName = new JTextField(14), apCity = new JTextField(10), apCountry = new JTextField(10);
        JButton addAp = new JButton("Add"), editAp = new JButton("Edit"), delAp = new JButton("Delete");
        ap.add(new JLabel("ID:"));      ap.add(apId);
        ap.add(new JLabel("Name:"));    ap.add(apName);
        ap.add(new JLabel("City:"));    ap.add(apCity);
        ap.add(new JLabel("Country:")); ap.add(apCountry);
        ap.add(addAp); ap.add(editAp); ap.add(delAp);
        addAp.addActionListener(e -> runAction(() -> service.addAirport(apId.getText().trim(), apName.getText().trim(), apCity.getText().trim(), apCountry.getText().trim())));
        editAp.addActionListener(e -> runAction(() -> service.updateAirport(apId.getText().trim(), apName.getText().trim(), apCity.getText().trim(), apCountry.getText().trim())));
        delAp.addActionListener(e -> runAction(() -> service.deleteAirport(apId.getText().trim())));

        // Aircraft
        JPanel ac = section("Manage Aircraft");
        JTextField acId = new JTextField(8);
        JComboBox<IdName> acAirline = comboAirlines();
        JTextField acModel = new JTextField(10);
        JTextField acCap = new JTextField(4);
        JButton addAc = new JButton("Add"), editAc = new JButton("Edit"), delAc = new JButton("Delete");
        ac.add(new JLabel("ID:"));       ac.add(acId);
        ac.add(new JLabel("Airline:"));  ac.add(acAirline);
        ac.add(new JLabel("Model:"));    ac.add(acModel);
        ac.add(new JLabel("Capacity:")); ac.add(acCap);
        ac.add(addAc); ac.add(editAc); ac.add(delAc);
        addAc.addActionListener(e -> runAction(() -> service.addAircraft(acId.getText().trim(), idOf(acAirline), acModel.getText().trim(), Integer.parseInt(acCap.getText().trim()))));
        editAc.addActionListener(e -> runAction(() -> service.updateAircraft(acId.getText().trim(), idOf(acAirline), acModel.getText().trim(), Integer.parseInt(acCap.getText().trim()))));
        delAc.addActionListener(e -> runAction(() -> service.deleteAircraft(acId.getText().trim())));

        // Flights
        JPanel fl = section("Manage Flights");
        JComboBox<IdName> flAirline = comboAirlines();
        JTextField flNo = new JTextField(6);
        JTextField flArr = new JTextField("11:00:00", 8);
        JComboBox<String> flType = new JComboBox<>(FLIGHT_TYPES);
        JTextField flDep = new JTextField("08:00:00", 8);
        JTextField flDays = new JTextField("MON,WED,FRI", 10);
        JComboBox<IdName> flAircraft = comboAircraft();
        JComboBox<IdName> flFrom = comboAirports();
        JComboBox<IdName> flTo   = comboAirports();
        JTextField flPrice = new JTextField("0.00", 6);
        JButton addFl = new JButton("Add"), editFl = new JButton("Edit"), delFl = new JButton("Delete");
        fl.add(new JLabel("Airline:"));  fl.add(flAirline);
        fl.add(new JLabel("Flight #:")); fl.add(flNo);
        fl.add(new JLabel("Type:"));     fl.add(flType);
        fl.add(new JLabel("Depart:"));   fl.add(flDep);
        fl.add(new JLabel("Arrive:"));   fl.add(flArr);
        fl.add(new JLabel("Days:"));     fl.add(flDays);
        fl.add(new JLabel("Aircraft:"));  fl.add(flAircraft);
        fl.add(new JLabel("From:"));     fl.add(flFrom);
        fl.add(new JLabel("To:"));       fl.add(flTo);
        fl.add(new JLabel("Price:"));    fl.add(flPrice);
        fl.add(addFl); fl.add(editFl); fl.add(delFl);
        addFl.addActionListener(e -> runAction(() -> service.addFlight(
                idOf(flAirline), flNo.getText().trim(),
                Time.valueOf(flArr.getText().trim()),
                (String) flType.getSelectedItem(),
                Time.valueOf(flDep.getText().trim()),
                flDays.getText().trim(),
                idOf(flAircraft), idOf(flFrom), idOf(flTo),
                parseDouble(flPrice.getText()))));
        editFl.addActionListener(e -> runAction(() -> service.updateFlight(
                idOf(flAirline), flNo.getText().trim(),
                Time.valueOf(flArr.getText().trim()),
                (String) flType.getSelectedItem(),
                Time.valueOf(flDep.getText().trim()),
                flDays.getText().trim(),
                idOf(flAircraft), idOf(flFrom), idOf(flTo),
                parseDouble(flPrice.getText()))));
        delFl.addActionListener(e -> runAction(() -> service.deleteFlight(idOf(flAirline), flNo.getText().trim())));

        root.add(ap); root.add(Box.createVerticalStrut(6));
        root.add(ac); root.add(Box.createVerticalStrut(6));
        root.add(fl);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildRepLookups() {
        JPanel root = column();

        JPanel wl = section("Waiting List for Flight");
        JComboBox<IdName> wlAirline = comboAirlines();
        JTextField wlFlight = new JTextField(6);
        JTextField wlDate = new JTextField(LocalDate.now().toString(), 10);
        JButton wlBtn = new JButton("View Waitlist");
        wl.add(new JLabel("Airline:")); wl.add(wlAirline);
        wl.add(new JLabel("Flight #:")); wl.add(wlFlight);
        wl.add(new JLabel("Date:")); wl.add(wlDate);
        wl.add(wlBtn);
        wlBtn.addActionListener(e -> runTable(() -> service.waitlistForFlight(idOf(wlAirline), wlFlight.getText().trim(), Date.valueOf(wlDate.getText().trim()))));

        JPanel afp = section("Flights for Airport (departing & arriving)");
        JComboBox<IdName> apCombo = comboAirports();
        JButton afpBtn = new JButton("List Flights");
        afp.add(new JLabel("Airport:")); afp.add(apCombo); afp.add(afpBtn);
        afpBtn.addActionListener(e -> runTable(() -> service.flightsForAirport(idOf(apCombo))));

        root.add(wl); root.add(Box.createVerticalStrut(6));
        root.add(afp);
        root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildRepQA() {
        JPanel root = column();

        JPanel pending = section("Unanswered Questions");
        JButton listBtn = new JButton("Show Unanswered");
        pending.add(listBtn);
        listBtn.addActionListener(e -> runTable(service::unansweredQuestions));

        JPanel reply = section("Reply to a Question");
        JTextField qid = new JTextField(14);
        JTextField answer = new JTextField(40);
        JButton replyBtn = new JButton("Submit Answer");
        reply.add(new JLabel("Question ID:")); reply.add(qid);
        reply.add(new JLabel("Answer:")); reply.add(answer);
        reply.add(replyBtn);
        replyBtn.addActionListener(e -> runAction(() -> {
            if (qid.getText().trim().isEmpty() || answer.getText().trim().isEmpty())
                throw new IllegalStateException("Question ID and answer text are required.");
            service.answerQuestion(qid.getText().trim(), session.getUserId(), answer.getText().trim());
            log("Answer submitted for " + qid.getText().trim() + ".");
            qid.setText(""); answer.setText("");
        }));

        root.add(pending); root.add(Box.createVerticalStrut(6));
        root.add(reply);
        root.add(Box.createVerticalGlue());
        return root;
    }

    // admin view
    private JTabbedPane buildAdminView() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Customers",  wrap(buildAdminCustomers()));
        tabs.addTab("Customer Reps", wrap(buildAdminReps()));
        tabs.addTab("Reports",    wrap(buildAdminReports()));
        return tabs;
    }

    private JPanel buildAdminCustomers() {
        JPanel root = column();
        JPanel p = section("Manage Customers");
        JTextField id = new JTextField(8), first = new JTextField(8), last = new JTextField(8),
                phone = new JTextField(10), email = new JTextField(14),
                username = new JTextField(10), password = new JTextField(10);
        JButton add = new JButton("Add"), edit = new JButton("Edit Info"),
                editCreds = new JButton("Edit Credentials"), del = new JButton("Delete");
        p.add(new JLabel("ID:"));       p.add(id);
        p.add(new JLabel("First:"));    p.add(first);
        p.add(new JLabel("Last:"));     p.add(last);
        p.add(new JLabel("Phone:"));    p.add(phone);
        p.add(new JLabel("Email:"));    p.add(email);
        p.add(new JLabel("Username:")); p.add(username);
        p.add(new JLabel("Password:")); p.add(password);
        p.add(add); p.add(edit); p.add(editCreds); p.add(del);
        add.addActionListener(e -> runAction(() -> service.addCustomer(
                id.getText().trim(), first.getText().trim(), last.getText().trim(),
                phone.getText().trim(), email.getText().trim(),
                username.getText().trim(), password.getText().trim())));
        edit.addActionListener(e -> runAction(() -> service.updateCustomer(
                id.getText().trim(), first.getText().trim(), last.getText().trim(),
                phone.getText().trim(), email.getText().trim())));
        editCreds.addActionListener(e -> runAction(() -> service.updateCustomerCredentials(
                id.getText().trim(), username.getText().trim(), password.getText().trim())));
        del.addActionListener(e -> runAction(() -> service.deleteCustomer(id.getText().trim())));
        root.add(p); root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildAdminReps() {
        JPanel root = column();
        JPanel p = section("Manage Customer Reps (with login credentials)");
        JTextField id = new JTextField(8), first = new JTextField(8), last = new JTextField(8),
                phone = new JTextField(10), email = new JTextField(14),
                username = new JTextField(10), password = new JTextField(10);
        JButton add = new JButton("Add"), edit = new JButton("Edit"), del = new JButton("Delete");
        p.add(new JLabel("Emp ID:")); p.add(id);
        p.add(new JLabel("First:")); p.add(first);
        p.add(new JLabel("Last:")); p.add(last);
        p.add(new JLabel("Phone:")); p.add(phone);
        p.add(new JLabel("Email:")); p.add(email);
        p.add(new JLabel("Username:")); p.add(username);
        p.add(new JLabel("Password:")); p.add(password);
        p.add(add); p.add(edit); p.add(del);
        add.addActionListener(e -> runAction(() -> service.addCustomerRep(id.getText().trim(), first.getText().trim(), last.getText().trim(), phone.getText().trim(), email.getText().trim(), username.getText().trim(), password.getText().trim())));
        edit.addActionListener(e -> runAction(() -> service.updateCustomerRep(id.getText().trim(), first.getText().trim(), last.getText().trim(), phone.getText().trim(), email.getText().trim(), username.getText().trim(), password.getText().trim())));
        del.addActionListener(e -> runAction(() -> service.deleteCustomerRep(id.getText().trim())));
        root.add(p); root.add(Box.createVerticalGlue());
        return root;
    }

    private JPanel buildAdminReports() {
        JPanel root = column();

        JPanel sales = section("Sales Report by Month");
        JTextField month = new JTextField("2026-04", 7);
        JButton salesBtn = new JButton("Run");
        sales.add(new JLabel("Month (YYYY-MM):")); sales.add(month); sales.add(salesBtn);
        salesBtn.addActionListener(e -> runTable(() -> service.salesReport(month.getText().trim())));

        JPanel byFlight = section("Reservations / Revenue by Flight");
        JComboBox<IdName> airlineCombo = comboAirlines();
        JTextField flightField = new JTextField(6);
        JButton resByFlight = new JButton("Reservations By Flight");
        JButton revByFlight = new JButton("Revenue By Flight");
        byFlight.add(new JLabel("Airline:")); byFlight.add(airlineCombo);
        byFlight.add(new JLabel("Flight #:")); byFlight.add(flightField);
        byFlight.add(resByFlight); byFlight.add(revByFlight);
        resByFlight.addActionListener(e -> runTable(() -> service.reservationsByFlight(idOf(airlineCombo), flightField.getText().trim())));
        revByFlight.addActionListener(e -> runTable(() -> service.revenueByFlight(idOf(airlineCombo), flightField.getText().trim())));

        JPanel byCust = section("Reservations / Revenue by Customer");
        JComboBox<IdName> custCombo = comboCustomers();
        JTextField first = new JTextField(8), last = new JTextField(8);
        JButton revByCust = new JButton("Revenue By Customer");
        JButton resByName = new JButton("Reservations By Customer Name");
        byCust.add(new JLabel("Customer:")); byCust.add(custCombo); byCust.add(revByCust);
        byCust.add(new JLabel("First:")); byCust.add(first);
        byCust.add(new JLabel("Last:"));  byCust.add(last); byCust.add(resByName);
        revByCust.addActionListener(e -> runTable(() -> service.revenueByCustomer(idOf(custCombo))));
        resByName.addActionListener(e -> runTable(() -> service.reservationsByCustomerName(first.getText().trim(), last.getText().trim())));

        JPanel byAirline = section("Revenue by Airline");
        JComboBox<IdName> aCombo = comboAirlines();
        JButton revByAirline = new JButton("Revenue By Airline");
        byAirline.add(new JLabel("Airline:")); byAirline.add(aCombo); byAirline.add(revByAirline);
        revByAirline.addActionListener(e -> runTable(() -> service.revenueByAirline(idOf(aCombo))));

        JPanel topAndActive = section("Top Customer / Most Active Flights");
        JButton topBtn = new JButton("Top Customer By Revenue");
        JButton activeBtn = new JButton("Most Active Flights");
        topAndActive.add(topBtn); topAndActive.add(activeBtn);
        topBtn.addActionListener(e -> runTable(service::topCustomerByRevenue));
        activeBtn.addActionListener(e -> runTable(service::mostActiveFlights));

        JPanel apFlights = section("Flights for an Airport");
        JComboBox<IdName> apCombo = comboAirports();
        JButton apBtn = new JButton("List Flights");
        apFlights.add(new JLabel("Airport:")); apFlights.add(apCombo); apFlights.add(apBtn);
        apBtn.addActionListener(e -> runTable(() -> service.flightsForAirport(idOf(apCombo))));

        root.add(sales);     root.add(Box.createVerticalStrut(6));
        root.add(byFlight);  root.add(Box.createVerticalStrut(6));
        root.add(byCust);    root.add(Box.createVerticalStrut(6));
        root.add(byAirline); root.add(Box.createVerticalStrut(6));
        root.add(topAndActive); root.add(Box.createVerticalStrut(6));
        root.add(apFlights);
        root.add(Box.createVerticalGlue());
        return root;
    }

    // utilities for building UI components and handling actions

    private JComboBox<IdName> comboAirlines() {
        JComboBox<IdName> cb = new JComboBox<>();
        try { for (IdName x : service.getAirlines()) cb.addItem(x); }
        catch (Exception ex) { log("Failed to load airlines: " + ex.getMessage()); }
        return cb;
    }

    private JComboBox<IdName> comboAirlinesWithAny() {
        JComboBox<IdName> cb = new JComboBox<>();
        cb.addItem(new IdName("", "(Any)"));
        try { for (IdName x : service.getAirlines()) cb.addItem(x); }
        catch (Exception ex) { log("Failed to load airlines: " + ex.getMessage()); }
        return cb;
    }

    private JComboBox<IdName> comboAirports() {
        JComboBox<IdName> cb = new JComboBox<>();
        try { for (IdName x : service.getAirports()) cb.addItem(x); }
        catch (Exception ex) { log("Failed to load airports: " + ex.getMessage()); }
        return cb;
    }

    private JComboBox<IdName> comboAircraft() {
        JComboBox<IdName> cb = new JComboBox<>();
        try { for (IdName x : service.getAircraft()) cb.addItem(x); }
        catch (Exception ex) { log("Failed to load aircraft: " + ex.getMessage()); }
        return cb;
    }

    private JComboBox<IdName> comboCustomers() {
        JComboBox<IdName> cb = new JComboBox<>();
        try { for (IdName x : service.getCustomers()) cb.addItem(x); }
        catch (Exception ex) { log("Failed to load customers: " + ex.getMessage()); }
        return cb;
    }

    private static String idOf(JComboBox<IdName> cb) {
        IdName x = (IdName) cb.getSelectedItem();
        return x == null ? null : x.getId();
    }

    private static double parseDouble(String s) {
        try { return Double.parseDouble(s.trim()); }
        catch (Exception ex) { return 0.0; }
    }

    private static Date[] exact(Date d) { return new Date[]{d, d}; }
    private static Date[] flex(Date d) {
        LocalDate ld = d.toLocalDate();
        return new Date[]{Date.valueOf(ld.minusDays(3)), Date.valueOf(ld.plusDays(3))};
    }

    /**
     * Read airline_id, flight_no, flight_date out of the currently-selected row in
     * the results table. Works for direct, indirect (uses leg-1 columns) and
     * round-trip search results. Uses column NAMES rather than indexes so it stays
     * robust if the search models change.
     */
    private String[] pickFlightFromSelection() {
        int viewRow = outputTable.getSelectedRow();
        if (viewRow < 0) return null;
        int row = outputTable.convertRowIndexToModel(viewRow);
        TableModel m = outputTable.getModel();

        Integer airlineCol = findCol(m, "Airline", "Leg1 Airline");
        Integer flightCol  = findCol(m, "Flight", "Leg1 Flight");
        Integer dateCol    = findCol(m, "Date");
        if (airlineCol == null || flightCol == null || dateCol == null) return null;

        Object airline = m.getValueAt(row, airlineCol);
        Object flight  = m.getValueAt(row, flightCol);
        Object date    = m.getValueAt(row, dateCol);
        if (airline == null || flight == null || date == null) return null;
        return new String[]{ airline.toString(), flight.toString(), date.toString() };
    }

    private static Integer findCol(TableModel m, String... names) {
        for (String name : names) {
            for (int i = 0; i < m.getColumnCount(); i++) {
                if (name.equalsIgnoreCase(m.getColumnName(i))) return i;
            }
        }
        return null;
    }

    private void applyResultFilter(String airlineId, String maxPriceStr,
                                String depFrom, String depTo,
                                String arrFrom, String arrTo) {
        @SuppressWarnings("unchecked")
        TableRowSorter<TableModel> sorter = (TableRowSorter<TableModel>) outputTable.getRowSorter();
        if (sorter == null) return;
        TableModel m = outputTable.getModel();
        Integer airlineCol = findCol(m, "Airline", "Leg1 Airline");
        Integer priceCol   = findCol(m, "Price", "Total Price");
        Integer depCol     = findCol(m, "Departure", "Leg1 Dep");
        Integer arrCol     = findCol(m, "Arrival",   "Leg2 Arr", "Leg1 Arr");

        java.util.List<RowFilter<Object,Object>> filters = new java.util.ArrayList<>();
        if (airlineId != null && !airlineId.isEmpty() && airlineCol != null) {
            filters.add(RowFilter.regexFilter("(?i)^" + java.util.regex.Pattern.quote(airlineId) + "$", airlineCol));
        }
        if (maxPriceStr != null && !maxPriceStr.isEmpty() && priceCol != null) {
            try {
                double max = Double.parseDouble(maxPriceStr);
                filters.add(RowFilter.numberFilter(RowFilter.ComparisonType.BEFORE, max + 0.01, priceCol));
            } catch (NumberFormatException ignored) {}
        }
        if (depCol != null) {
            if (depFrom != null && !depFrom.isEmpty()) filters.add(timeAtLeast(depFrom, depCol));
            if (depTo   != null && !depTo.isEmpty())   filters.add(timeAtMost(depTo,   depCol));
        }
        if (arrCol != null) {
            if (arrFrom != null && !arrFrom.isEmpty()) filters.add(timeAtLeast(arrFrom, arrCol));
            if (arrTo   != null && !arrTo.isEmpty())   filters.add(timeAtMost(arrTo,   arrCol));
        }
        sorter.setRowFilter(filters.isEmpty() ? null : RowFilter.andFilter(filters));
        log("Filter applied.");
    }

    // Normalize a user-typed time to canonical HH:mm:ss for string comparison
    private static String normalizeTime(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty()) return null;
        if (s.matches("\\d{1,2}"))               return pad(s) + ":00:00";
        if (s.matches("\\d{1,2}:\\d{2}"))        return pad(s.substring(0, s.indexOf(':'))) + s.substring(s.indexOf(':')) + ":00";
        if (s.matches("\\d{1,2}:\\d{2}:\\d{2}")) return pad(s.substring(0, s.indexOf(':'))) + s.substring(s.indexOf(':'));
        return null;
    }
    private static String pad(String h) { return h.length() == 1 ? "0" + h : h; }

    private static RowFilter<Object,Object> timeAtLeast(String userInput, int col) {
        final String t = normalizeTime(userInput);
        if (t == null) return RowFilter.regexFilter(".*", col); // unparseable input -> no-op
        return new RowFilter<Object,Object>() {
            @Override public boolean include(Entry<? extends Object, ? extends Object> entry) {
                Object v = entry.getValue(col);
                return v != null && v.toString().compareTo(t) >= 0;
            }
        };
    }

    private static RowFilter<Object,Object> timeAtMost(String userInput, int col) {
        final String t = normalizeTime(userInput);
        if (t == null) return RowFilter.regexFilter(".*", col);
        return new RowFilter<Object,Object>() {
            @Override public boolean include(Entry<? extends Object, ? extends Object> entry) {
                Object v = entry.getValue(col);
                return v != null && v.toString().compareTo(t) <= 0;
            }
        };
    }

    private void clearResultFilter() {
        @SuppressWarnings("unchecked")
        TableRowSorter<TableModel> sorter = (TableRowSorter<TableModel>) outputTable.getRowSorter();
        if (sorter != null) sorter.setRowFilter(null);
        log("Filter cleared.");
    }

    private interface TableSupplier { DefaultTableModel get() throws Exception; }
    private interface Action        { void run() throws Exception; }

    private void runTable(TableSupplier supplier) {
        try {
            DefaultTableModel m = supplier.get();
            outputTable.setModel(m);
            outputTable.setRowSorter(new TableRowSorter<>(m));
            log("Query completed (" + m.getRowCount() + " rows). Click column headers to sort.");
        } catch (Exception ex) {
            log("Error: " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void runAction(Action action) {
        try
        {
            action.run();
            } catch (Exception ex) {
            log("Error: " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
    }

    private void log(String message) {
        statusArea.append(message + "\n");
        statusArea.setCaretPosition(statusArea.getDocument().getLength());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}