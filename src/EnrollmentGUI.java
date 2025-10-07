
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.*;

import com.digitalpersona.uareu.*;

public class EnrollmentGUI extends JPanel implements ActionListener {

    private static final long serialVersionUID = 1L;
    private static final String ACT_BACK = "back";

    private CaptureThread m_capture;
    private Reader m_reader;
    private JDialog m_dlgParent;
    private JTextArea m_text;

    private final String m_strPrompt = "Enrollment started\nPut any finger on the reader\n\n";

    public EnrollmentGUI(Reader reader) {
        m_reader = reader;

        BoxLayout layout = new BoxLayout(this, BoxLayout.Y_AXIS);
        setLayout(layout);

        m_text = new JTextArea(22, 1);
        m_text.setEditable(false);
        JScrollPane scroll = new JScrollPane(m_text);
        add(scroll);
        Dimension dm = scroll.getPreferredSize();
        dm.width = 380;
        scroll.setPreferredSize(dm);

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
                FingerprintDAO.saveFingerprint(evt.capture_result.image.getData());
                m_text.append("✅ Fingerprint added to database!\n\n");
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
        if (m_capture != null) {
            m_capture.join(1000);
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
        m_text.append(m_strPrompt);

        m_dlgParent = dlgParent;
        m_dlgParent.setContentPane(this);
        m_dlgParent.pack();
        m_dlgParent.setLocationRelativeTo(null);
        m_dlgParent.toFront();
        m_dlgParent.setVisible(true);

        StopCaptureThread();
        WaitForCaptureThread();

        try {
            m_reader.Close();
        } catch (UareUException ignored) {
        }
    }

    public static void Run(Reader reader) {
        JDialog dlg = new JDialog((JDialog) null, "Enrollment", true);
        EnrollmentGUI gui = new EnrollmentGUI(reader);
        gui.doModal(dlg);
    }

    public static void main(String[] args) {
        try {
            ReaderCollection collection = UareUGlobal.GetReaderCollection();
            collection.GetReaders();

            if (collection.size() > 0) {
                Reader reader = collection.get(0);
                System.out.println("✅ Using reader: " + reader.GetDescription().name);
                EnrollmentGUI.Run(reader);
            } else {
                System.out.println("⚠️ No fingerprint readers found.");
            }

            UareUGlobal.DestroyReaderCollection();
        } catch (UareUException e) {
            e.printStackTrace();
        }
    }
}
