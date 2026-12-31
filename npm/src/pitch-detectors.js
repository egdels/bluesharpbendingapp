// Pitch Detection Algorithms
export { default as YINPitchDetector } from '../../webapp/src/main/resources/static/scripts/YINPitchDetector.js';
export { default as MPMPitchDetector } from '../../webapp/src/main/resources/static/scripts/MPMPitchDetector.js';
export { default as HybridPitchDetector } from '../../webapp/src/main/resources/static/scripts/HybridPitchDetector.js';
// The methods themselves, for a detector with its own settings
export { default as McLeodMethod } from '../../webapp/src/main/resources/static/scripts/McLeodMethod.js';
export { default as YinMethod } from '../../webapp/src/main/resources/static/scripts/YinMethod.js';
// Cuts a stream of samples into overlapping frames and asks a detector for each
export { default as PitchListener } from '../../webapp/src/main/resources/static/scripts/PitchListener.js';
