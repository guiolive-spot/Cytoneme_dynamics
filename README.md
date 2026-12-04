# Cytoneme_dynamics (version 2)

An upgrade of the **Cytoneme Analysis tool** published with:

> Barbosa, G.O. & Kornberg, T.B. (2022). Protocol for ex vivo time lapse imaging of *Drosophila melanogaster*
> cytonemes. *STAR Protocols* 3, 101138. https://doi.org/10.1016/j.xpro.2022.101138

The original tool (ImageJ macro and R pipeline) is at https://github.com/gbarbosabio/Cytoneme_dynamics
(Zenodo: https://doi.org/10.5281/zenodo.5787143). This repository keeps that history and adds a Fiji
plugin and a web app that do the same job more easily and with more measurements. If you use these tools,
please cite the paper above.

**Web app:** https://guiolive-spot.github.io/Cytoneme_dynamics/

**Tutorial (PDF):** [docs/Cytoneme_Analysis_v2_Tutorial.pdf](docs/Cytoneme_Analysis_v2_Tutorial.pdf). It covers plugin installation, tracing, moving the files and analysis in the web app.

## Version 2

* **[`fiji-plugin/`](fiji-plugin/)**: *Cytoneme Analyzer*, a Fiji/ImageJ plugin that replaces the macro toolset.
  You get one control panel and a measurement table you can edit. IDs are sequential and never collide, and
  sessions save automatically and can be resumed. Measuring the same frame twice replaces the earlier trace,
  and a built-in Z projection removes the manual preparation step. Each trace also gets extra morphometrics:
  tortuosity, direction and intensity. Install by dropping the jar into `Fiji.app/plugins`.
* **[`webapp/`](webapp/)**: *Cytoneme Dynamics Analyzer* ([open it](https://guiolive-spot.github.io/Cytoneme_dynamics/)), a web page that replaces the RStudio step. Drop the
  measurement files and get all the original graphs plus statistics and new dynamics plots. It runs in the
  browser and nothing is uploaded. It reads both the new plugin files and the files of the original macro.
* [`docs/DATA_FORMAT.md`](docs/DATA_FORMAT.md): the file format shared by the two tools.

The original macro (`Cytoneme.ijm`) and R script are kept unchanged below for reproducibility of the 2022 protocol.

## Version 1 (STAR Protocols 2022)
This repository contains the Cytoneme Analysis tool file to be installed at Imagej/FIJI and the R pipeline analysis to convert the ImageJ/FIJI dataset file output into data spreadsheets and analysis graphs using R/RStudios

Video Method S1: Installation of FIJI/ImageJ Cytoneme Analysis Tool video tutorial.

https://user-images.githubusercontent.com/16870811/138750483-6def3f08-a50c-4d8b-8ec5-68cc8d3c648d.mp4

Video Method S2: Cytoneme length measurement using FIJI/ImageJ Cytoneme Analysis Tool video tutorial.

https://www.youtube.com/watch?v=puYMtgEGAAc

Video Method S3: Data processing in RStudio ofcytoneme length made on FIJI.

https://youtu.be/XJGPdVPgv1E

<a href="https://zenodo.org/badge/latestdoi/409833006"><img src="https://zenodo.org/badge/409833006.svg" alt="DOI"></a>
