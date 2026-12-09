# Reader for BOOX Go 6

Android reader targeted at a 6-inch, 300-PPI E Ink display (1448 x 1072).

## Included
- Two library tabs: all supported files and folder navigation.
- Storage Access Framework folder permission.
- Full-screen reading screen with discreet right-side page arrows and vertical page scrubber.
- Pinch zoom and per-document saved page, zoom and pan position.
- PDF rendering via Android PdfRenderer.
- Text display for TXT, Markdown, HTML, RTF, CSV and MATLAB M source.
- Basic text extraction from EPUB, DOCX and XLSX.
- GitHub Actions builds a debug APK on pushes to main.

## Format limitations
PDF is rendered page-by-page. EPUB, DOCX and XLSX are extracted to plain text; complex layout, images, formulas and some document structures are not preserved. Legacy binary DOC and XLS are not supported yet. MATLAB source is displayed only and is never executed.

## Build
Open Actions, select the latest Android build, and download the Reader-debug-apk artifact.
