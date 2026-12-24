//! Prizpusobeni klepani: o kolik uzivatel klepa vedle stredu klaves s pismeny.
//! Posuny jsou v sirkach / vyskach klavesy, takze plati pro kazdou velikost klavesnice.

/// Nejmene vzorku, nez se posun pouzije.
const MIN_SAMPLES: u32 = 20;
/// Nejvetsi posun; stred klavesy tak zustane vzdy jeji.
const MAX_OFFSET: f32 = 0.2;
/// Vzorek dal od stredu klavesy se bere jako omyl, ne jako zvyk.
const MAX_SAMPLE: f32 = 0.8;
/// Pri plnem okne se starsi vzorky postupne zapominaji.
const WINDOW: u32 = 200;

#[derive(Debug, Clone, PartialEq)]
pub struct TapModel {
    pub sum: [(f32, f32); 26],
    pub n: [u32; 26],
}

impl Default for TapModel {
    fn default() -> Self {
        TapModel { sum: [(0.0, 0.0); 26], n: [0; 26] }
    }
}

impl TapModel {
    /// Zapocita klepnuti na pismeno `key` (0 = a) s odchylkou od jeho stredu.
    pub fn add(&mut self, key: usize, dx: f32, dy: f32) -> bool {
        if key >= 26 || !(dx.abs() <= MAX_SAMPLE && dy.abs() <= MAX_SAMPLE) {
            return false;
        }
        if self.n[key] >= WINDOW {
            let keep = (WINDOW - 1) as f32 / self.n[key] as f32;
            self.sum[key].0 *= keep;
            self.sum[key].1 *= keep;
            self.n[key] = WINDOW - 1;
        }
        self.sum[key].0 += dx;
        self.sum[key].1 += dy;
        self.n[key] += 1;
        true
    }

    pub fn offset(&self, key: usize) -> (f32, f32) {
        if key >= 26 || self.n[key] < MIN_SAMPLES {
            return (0.0, 0.0);
        }
        let n = self.n[key] as f32;
        let fix = |v: f32| if v.is_finite() { (v / n).clamp(-MAX_OFFSET, MAX_OFFSET) } else { 0.0 };
        (fix(self.sum[key].0), fix(self.sum[key].1))
    }

    /// "dx,dy;" pro a az z.
    pub fn encode(&self) -> String {
        (0..26).map(|k| self.offset(k)).map(|(x, y)| format!("{x:.3},{y:.3};")).collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn offset_needs_samples_and_is_clamped() {
        let mut m = TapModel::default();
        for _ in 0..MIN_SAMPLES - 1 {
            assert!(m.add(4, 0.5, 0.1));
        }
        assert_eq!(m.offset(4), (0.0, 0.0));
        m.add(4, 0.5, 0.1);
        assert_eq!(m.offset(4).0, MAX_OFFSET);
        assert!((m.offset(4).1 - 0.1).abs() < 1e-4);
        assert!(!m.add(4, 2.0, 0.0) && !m.add(4, f32::NAN, 0.0) && !m.add(26, 0.0, 0.0));
        for _ in 0..1000 {
            m.add(4, -0.1, 0.0);
        }
        assert!(m.offset(4).0 < -0.05 && m.n[4] <= WINDOW);
    }
}
