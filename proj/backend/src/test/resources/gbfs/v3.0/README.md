# GBFS v3.0 JSON schemas (T9)

Official JSON schemas of the General Bikeshare Feed Specification v3.0, used by the contract
tests of the public GBFS feed. Each file of the feed is validated against the schema of the same
name.

- Source: [MobilityData/gbfs-json-schema](https://github.com/MobilityData/gbfs-json-schema),
  folder `v3.0`
- Commit: `c951bf709d2f5bc6d001033199e1af4670884253`
- Licence: Apache License 2.0 (the licence of the source repository)
- JSON Schema dialect: draft-07

The files are copied unchanged. Do not edit them: to move to another GBFS version or schema fix,
copy the new files from the source repository and update the commit above.

| File | Feed file |
| --- | --- |
| `gbfs.json` | discovery |
| `system_information.json` | system information |
| `vehicle_types.json` | vehicle types |
| `station_information.json` | hubs as stations |
| `station_status.json` | availability per hub |
