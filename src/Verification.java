import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import com.digitalpersona.uareu.*;

public class Verification extends JPanel implements ActionListener {

    private static final long serialVersionUID = 6;
    private static final String ACT_BACK = "back";

    private CaptureThread m_capture;
    private Reader m_reader;
    private JDialog m_dlgParent;
    private JTextArea m_text;

    private final String m_strPrompt1 = "Verification started\nPut any finger on the reader\n\n";

    private Verification(Reader reader) {
        m_reader = reader;

        BoxLayout layout = new BoxLayout(this, BoxLayout.Y_AXIS);
        setLayout(layout);

        m_text = new JTextArea(22, 1);
        m_text.setEditable(false);
        JScrollPane paneReader = new JScrollPane(m_text);
        add(paneReader);
        Dimension dm = paneReader.getPreferredSize();
        dm.width = 380;
        paneReader.setPreferredSize(dm);

        add(Box.createVerticalStrut(5));

        JButton btnBack = new JButton("Back");
        btnBack.setActionCommand(ACT_BACK);
        btnBack.addActionListener(this);
        add(btnBack);

        add(Box.createVerticalStrut(5));
        setOpaque(true);
    }

    public void actionPerformed(ActionEvent e) {
        if (e.getActionCommand().equals(ACT_BACK)) {
            StopCaptureThread();
            m_dlgParent.setVisible(false);
        } else if (e.getActionCommand().equals(CaptureThread.ACT_CAPTURE)) {
            CaptureThread.CaptureEvent evt = (CaptureThread.CaptureEvent) e;
            if (evt.capture_result != null && evt.capture_result.quality == Reader.CaptureQuality.GOOD) {
                try {
                    processCapturedFingerprint(evt.capture_result.image);
                } catch (SQLException ex) {
                    Logger.getLogger(Verification.class.getName()).log(Level.SEVERE, null, ex);
                }
                WaitForCaptureThread();
                StartCaptureThread();
            }
        }
    }

    private void StartCaptureThread() {
        m_capture = new CaptureThread(m_reader, false, Fid.Format.ANSI_381_2004, Reader.ImageProcessing.IMG_PROC_DEFAULT);
        m_capture.start(this);
    }

    private void StopCaptureThread() {
        if (m_capture != null) {
            m_capture.cancel();
        }
    }

    private void WaitForCaptureThread() {
        if (m_capture != null) m_capture.join(1000);
    }

    private void processCapturedFingerprint(Fid fid) throws SQLException {
        Engine engine = UareUGlobal.GetEngine();
        try {
            Fmd capturedFmd = engine.CreateFmd(fid, Fmd.Format.ANSI_378_2004);
            ResultSet rs = FingerprintDAO.getAllFingerprints();
            boolean matched = false;

            if (rs != null) {
                while (rs.next()) {
                    byte[] storedData = rs.getBytes("TEMPLATE");
                    int width = fid.getViews()[0].getWidth();
                    int height = fid.getViews()[0].getHeight();
                    int resolution = fid.getImageResolution();
                    int finger_position = fid.getViews()[0].getFingerPosition();
                    int cbeff_id = fid.getCbeffId();

                    Fmd storedFmd = engine.CreateFmd(storedData, width, height, resolution, finger_position, cbeff_id, Fmd.Format.ANSI_378_2004);
                    int score = engine.Compare(capturedFmd, 0, storedFmd, 0);

                    if (score < Engine.PROBABILITY_ONE / 100000) {
                        matched = true;
                        break;
                    }
                }
            }

            m_text.append(matched ? "✅ Fingerprint matched!\n\n" : "❌ Fingerprint did not match.\n\n");
        } catch (UareUException e) {
            m_text.append("❌ Error processing fingerprint: " + e.getMessage() + "\n");
        }
    }

    private void doModal(JDialog dlgParent) {
        try {
            m_reader.Open(Reader.Priority.COOPERATIVE);
        } catch (UareUException e) {
            m_text.append("❌ Error opening reader: " + e.getMessage());
            return;
        }

        StartCaptureThread();
        m_text.append(m_strPrompt1);

        m_dlgParent = dlgParent;
        m_dlgParent.setContentPane(this);
        m_dlgParent.pack();
        m_dlgParent.setLocationRelativeTo(null);
        m_dlgParent.toFront();
        m_dlgParent.setVisible(true);

        StopCaptureThread();
        WaitForCaptureThread();

        try { m_reader.Close(); } catch (UareUException ignored) {}
    }

    public static void Run(Reader reader) {
        JDialog dlg = new JDialog((JDialog) null, "Verification", true);
        Verification verification = new Verification(reader);
        verification.doModal(dlg);
    }

    public static void main(String[] args) {
        try {
            ReaderCollection collection = UareUGlobal.GetReaderCollection();
            collection.GetReaders();

            if (collection.size() > 0) {
                Reader reader = collection.get(0);
                System.out.println("✅ Using reader: " + reader.GetDescription().name);
                Verification.Run(reader);
            } else {
                System.out.println("⚠️ No fingerprint readers found.");
            }

            UareUGlobal.DestroyReaderCollection();
        } catch (UareUException e) {
            e.printStackTrace();
        }
    }
}
